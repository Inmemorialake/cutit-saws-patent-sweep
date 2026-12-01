package co.edu.univalle.patentsweep.service;

import co.edu.univalle.patentsweep.config.AsyncConfig;
import co.edu.univalle.patentsweep.exception.IntegracionExternaException;
import co.edu.univalle.patentsweep.exception.ServicioNoDisponibleException;
import co.edu.univalle.patentsweep.integration.MaterialesClient;
import co.edu.univalle.patentsweep.integration.dto.DictamenPatenteDTO;
import co.edu.univalle.patentsweep.integration.dto.FormulaExternaDTO;
import co.edu.univalle.patentsweep.integration.dto.PatenteExternaDTO;
import co.edu.univalle.patentsweep.integration.port.FuentePatentesPort;
import co.edu.univalle.patentsweep.model.Configuracion;
import co.edu.univalle.patentsweep.model.Conflicto;
import co.edu.univalle.patentsweep.model.EvaluacionFormula;
import co.edu.univalle.patentsweep.model.enums.EstadoEvaluacion;
import co.edu.univalle.patentsweep.model.enums.OrigenRevision;
import co.edu.univalle.patentsweep.model.enums.ResultadoRevision;
import co.edu.univalle.patentsweep.repository.EvaluacionFormulaRepository;
import io.github.resilience4j.circuitbreaker.CallNotPermittedException;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;



/**
 * Evaluación en segundo plano de una fórmula (PB HU-03, criterios 4, 5 y 7). Corre en su propio pool para no
 * competir con las peticiones REST ni con el pool de integraciones. Es un bean aparte de
 * {@link EvaluacionService} para que el proxy de {@code @Async} se aplique.
 */
@Service
public class EvaluacionProcesador {

    static final String MENSAJE_FALLO = "No fue posible completar la evaluación de la fórmula";

    private static final Logger LOG = LoggerFactory.getLogger(EvaluacionProcesador.class);
    private static final String USUARIO_SISTEMA = "SISTEMA";
    private static final String DICTAMEN_SIN_INFRACCION = "SIN_INFRACCION";
    private static final String DICTAMEN_INFRACCION = "INFRACCION";
    private static final String UNIDAD_MESES = "MESES";

    private final EvaluacionFormulaRepository evaluacionRepository;
    private final MaterialesClient materialesClient;
    private final FuentePatentesPort fuentePatentes;
    private final MotorCoincidencias motorCoincidencias;
    private final ConfiguracionService configuracionService;
    private final ConflictoService conflictoService;
    private final HistorialService historialService;
    private final Clock reloj;

    public EvaluacionProcesador(EvaluacionFormulaRepository evaluacionRepository, MaterialesClient materialesClient,
                                FuentePatentesPort fuentePatentes, MotorCoincidencias motorCoincidencias,
                                ConfiguracionService configuracionService, ConflictoService conflictoService,
                                HistorialService historialService, Clock reloj) {
        this.evaluacionRepository = evaluacionRepository;
        this.materialesClient = materialesClient;
        this.fuentePatentes = fuentePatentes;
        this.motorCoincidencias = motorCoincidencias;
        this.configuracionService = configuracionService;
        this.conflictoService = conflictoService;
        this.historialService = historialService;
        this.reloj = reloj;
    }

    /** El traceId llega como parámetro porque el MDC no se hereda al hilo secundario. */
    @Async(AsyncConfig.EJECUTOR_EVALUACIONES)
    public void procesar(UUID evaluacionId, String traceId) {
        if (traceId != null) {
            MDC.put("traceId", traceId);
        }
        try {
            Optional<EvaluacionFormula> encontrada = evaluacionRepository.findById(evaluacionId);
            if (encontrada.isEmpty()) {
                LOG.error("No existe la evaluación {}; no se procesa", evaluacionId);
                return;
            }
            EvaluacionFormula evaluacion = encontrada.get();
            if (evaluacion.getDictamen() != null || evaluacion.getEstado() != EstadoEvaluacion.EN_PROCESO) {
                LOG.info("La evaluación {} ya fue procesada; no se procesa de nuevo", evaluacion.getTicket());
                return;
            }
            Progreso progreso = new Progreso(evaluacion.getTicket());
            ResultadoEvaluacion resultado;
            try {
                resultado = evaluar(evaluacion, progreso);
            } catch (RuntimeException causa) {
                registrarFallo(evaluacion, progreso, causa);
                return;
            }
            try {
                enviarDictamen(evaluacion, resultado, traceId);
            } catch (RuntimeException causa) {
                LOG.error("No se pudo guardar el resultado del envío del dictamen para {} (ticket {}): {}",
                        evaluacion.getFormulaId(), evaluacion.getTicket(), causa.getMessage(), causa);
            }
        } finally {
            MDC.remove("traceId");
        }
    }


    private ResultadoEvaluacion evaluar(EvaluacionFormula evaluacion, Progreso progreso) {
        String formulaId = evaluacion.getFormulaId();
        LOG.info("Evaluando la fórmula {} (ticket {})", formulaId, evaluacion.getTicket());

        // 4.1: los reintentos y el límite de 20 s por intento ya los aplican los clientes (4.4).
        FormulaExternaDTO formula = materialesClient.obtenerFormula(formulaId);
        progreso.version = formula.versionRegistrada();
        Configuracion configuracion = configuracionService.criteriosVigentes();
        LocalDate desde = calcularFechaDesde(configuracion);
        List<String> terminos = motorCoincidencias.terminosDeBusqueda(formula);
        progreso.parametros = armarParametros(evaluacion, configuracion, desde, formula, terminos, List.of());

        // 4.2: búsqueda en la fuente externa y regla de coincidencia de HU-01.
        List<PatenteExternaDTO> candidatas =
                fuentePatentes.buscarPatentes(terminos, configuracion.getClasificaciones(), desde);
        List<PatenteExternaDTO> coincidencias = motorCoincidencias.filtrarConflictos(formula, candidatas);

        // 4.3: conflictos nuevos sin duplicar por fórmula y patente, y evento EVALUACION_AUTOMATICA en el historial.
        Map<String, Object> parametros = armarParametros(evaluacion, configuracion, desde, formula, terminos, candidatas);
        progreso.parametros = parametros;
        conflictoService.registrarNuevos(formula, USUARIO_SISTEMA, OrigenRevision.EVALUACION_AUTOMATICA,
                coincidencias, parametros);

        List<Conflicto> vigentes = conflictoService.vigentes(formulaId);
        evaluacion.setComponentes(formula.foto());
        evaluacion.setDictamen(vigentes.isEmpty() ? DICTAMEN_SIN_INFRACCION : DICTAMEN_INFRACCION);
        evaluacionRepository.save(evaluacion);
        LOG.info("Evaluación {} de {} lista: {} ({} conflictos vigentes)",
                evaluacion.getTicket(), formulaId, evaluacion.getDictamen(), vigentes.size());
        return new ResultadoEvaluacion(formula, vigentes);
    }

    private void enviarDictamen(EvaluacionFormula evaluacion, ResultadoEvaluacion resultado, String traceId) {
        List<String> patentes = resultado.conflictos().stream()
                .map(Conflicto::getPatente)
                .map(patente -> patente.getCodigoPatente())
                .distinct()
                .sorted()
                .toList();
        DictamenPatenteDTO dictamen = new DictamenPatenteDTO(
                evaluacion.getFormulaId(),
                resultado.formula().versionRegistrada(),
                evaluacion.getTicket(),
                evaluacion.getDictamen(),
                patentes,
                patentes.size(),
                LocalDateTime.now(reloj),
                traceId);
        AtomicInteger intentos = new AtomicInteger();
        try {
            materialesClient.enviarDictamen(dictamen, intentos::incrementAndGet);
            evaluacion.setEstado(EstadoEvaluacion.COMPLETADA);
            evaluacion.setMensajeError(null);
            LOG.info("Dictamen de la evaluación {} enviado a Materiales/Fórmulas", evaluacion.getTicket());
        } catch (IntegracionExternaException causa) {
            evaluacion.setEstado(EstadoEvaluacion.FALLIDA);
            evaluacion.setMensajeError(causa.getMessage());
            LOG.error("Materiales/Fórmulas rechazó el dictamen de {} (ticket {}): {}",
                    evaluacion.getFormulaId(), evaluacion.getTicket(), causa.getMessage());
        } catch (ServicioNoDisponibleException | CallNotPermittedException causa) {
            evaluacion.setEstado(EstadoEvaluacion.PENDIENTE_DE_ENVIO);
            evaluacion.setMensajeError(causa.getMessage());
            LOG.error("No se pudo comunicar con Materiales/Fórmulas para enviar el dictamen de {} "
                            + "(ticket {}); queda pendiente: {}",
                    evaluacion.getFormulaId(), evaluacion.getTicket(), causa.getMessage());
        } catch (RuntimeException causa) {
            evaluacion.setEstado(EstadoEvaluacion.FALLIDA);
            evaluacion.setMensajeError(Objects.toString(causa.getMessage(), causa.getClass().getSimpleName()));
            LOG.error("Error interno al enviar el dictamen de {} (ticket {})",
                    evaluacion.getFormulaId(), evaluacion.getTicket(), causa);
        } finally {
            evaluacion.setIntentosCallback(intentos.get());
            evaluacion.setFechaFinalizacion(LocalDateTime.now(reloj));
            evaluacionRepository.save(evaluacion);
        }
    }

    /**
     * PB HU-03, criterio 7: no se pudo evaluar, así que no hay dictamen que enviar. La evaluación pasa a
     * FALLIDA y el historial recibe un evento FALLO_TECNICO. Cada paso se protege por separado: que falle
     * el historial no debe impedir marcar la evaluación, ni al revés.
     */
    private void registrarFallo(EvaluacionFormula evaluacion, Progreso progreso, RuntimeException causa) {
        String detalle = Objects.toString(causa.getMessage(), causa.getClass().getSimpleName());
        LOG.error("{} {} (ticket {}): {}", MENSAJE_FALLO, evaluacion.getFormulaId(), evaluacion.getTicket(),
                detalle, causa);
        LocalDateTime ahora = LocalDateTime.now(reloj);
        try {
            evaluacion.setEstado(EstadoEvaluacion.FALLIDA);
            evaluacion.setFechaFinalizacion(ahora);
            evaluacion.setMensajeError(detalle);
            evaluacionRepository.save(evaluacion);
        } catch (RuntimeException e) {
            LOG.error("No se pudo marcar como FALLIDA la evaluación {}: {}", evaluacion.getTicket(), e.getMessage());
        }
        try {
            historialService.registrar(evaluacion.getFormulaId(), progreso.version, USUARIO_SISTEMA,
                    OrigenRevision.EVALUACION_AUTOMATICA, ResultadoRevision.FALLO_TECNICO, progreso.parametros,
                    detalle, ahora);
        } catch (RuntimeException e) {
            LOG.error("No se pudo registrar el fallo técnico de {} en el historial: {}",
                    evaluacion.getFormulaId(), e.getMessage());
        }
    }


    /** Misma regla que BusquedaService (HU-10, 2.2): sin rango configurado no se limita por fecha. */
    private LocalDate calcularFechaDesde(Configuracion configuracion) {
        if (configuracion.getRangoCantidad() == null || configuracion.getRangoUnidad() == null) {
            return null;
        }
        LocalDate hoy = LocalDate.now(reloj);
        return UNIDAD_MESES.equals(configuracion.getRangoUnidad())
                ? hoy.minusMonths(configuracion.getRangoCantidad())
                : hoy.minusYears(configuracion.getRangoCantidad());
    }

    private static Map<String, Object> armarParametros(EvaluacionFormula evaluacion, Configuracion configuracion,
                                                       LocalDate desde, FormulaExternaDTO formula,
                                                       List<String> terminos, List<PatenteExternaDTO> candidatas) {
        Map<String, Object> parametros = new LinkedHashMap<>();
        parametros.put("ticketEvaluacionId", evaluacion.getTicket());
        parametros.put("formula", formula.foto());
        parametros.put("terminosBusqueda", terminos);
        parametros.put("clasificaciones", configuracion.getClasificaciones());
        parametros.put("fechaSolicitudDesde", desde == null ? null : desde.toString());
        parametros.put("patentesCandidatas", candidatas.stream().map(PatenteExternaDTO::patenteId).toList());
        return parametros;
    }

    /** Lo que se sabe de la evaluación hasta el momento, para dejarlo en el historial si algo falla. */
    private static final class Progreso {
        private String version = FormulaExternaDTO.SIN_VERSION;
        private Map<String, Object> parametros;

        private Progreso(String ticket) {
            this.parametros = new LinkedHashMap<>(Map.of("ticketEvaluacionId", ticket));
        }
    }

    private record ResultadoEvaluacion(FormulaExternaDTO formula, List<Conflicto> conflictos) {
    }

}
