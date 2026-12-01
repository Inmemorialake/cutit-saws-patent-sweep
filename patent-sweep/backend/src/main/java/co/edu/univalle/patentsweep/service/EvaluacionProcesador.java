package co.edu.univalle.patentsweep.service;

import co.edu.univalle.patentsweep.config.AsyncConfig;
import co.edu.univalle.patentsweep.integration.MaterialesClient;
import co.edu.univalle.patentsweep.integration.dto.FormulaExternaDTO;
import co.edu.univalle.patentsweep.integration.dto.PatenteExternaDTO;
import co.edu.univalle.patentsweep.integration.port.FuentePatentesPort;
import co.edu.univalle.patentsweep.model.Configuracion;
import co.edu.univalle.patentsweep.model.Conflicto;
import co.edu.univalle.patentsweep.model.EvaluacionFormula;
import co.edu.univalle.patentsweep.model.enums.OrigenRevision;
import co.edu.univalle.patentsweep.repository.EvaluacionFormulaRepository;
import java.time.Clock;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;



/**
 * Evaluación en segundo plano de una fórmula (PB HU-03, criterio 4). Corre en su propio pool para no
 * competir con las peticiones REST ni con el pool de integraciones. Es un bean aparte de
 * {@link EvaluacionService} para que el proxy de {@code @Async} se aplique.
 */
public class EvaluacionProcesador {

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
    private final Clock reloj;

    public EvaluacionProcesador(EvaluacionFormulaRepository evaluacionRepository, MaterialesClient materialesClient,
                                FuentePatentesPort fuentePatentes, MotorCoincidencias motorCoincidencias,
                                ConfiguracionService configuracionService, ConflictoService conflictoService,
                                Clock reloj) {
        this.evaluacionRepository = evaluacionRepository;
        this.materialesClient = materialesClient;
        this.fuentePatentes = fuentePatentes;
        this.motorCoincidencias = motorCoincidencias;
        this.configuracionService = configuracionService;
        this.conflictoService = conflictoService;
        this.reloj = reloj;
    }

    /** El traceId llega como parámetro porque el MDC no se hereda al hilo secundario. */
    @Async(AsyncConfig.EJECUTOR_EVALUACIONES)
     public void procesar(UUID evaluacionId, String traceId) {
        if (traceId != null) {
            MDC.put("traceId", traceId);
        }
        try {
            evaluar(evaluacionId);
        } finally {
            MDC.remove("traceId");
        }
    }

    private void evaluar(UUID evaluacionId) {

        EvaluacionFormula evaluacion = evaluacionRepository.findById(evaluacionId)
                .orElseThrow(() -> new IllegalStateException("No existe la evaluación " + evaluacionId));
        
        if (evaluacion.getDictamen() != null) {
            LOG.info("La evaluación {} ya tiene dictamen; no se procesa de nuevo", evaluacion.getTicket());
            return;
        }

        String formulaId = evaluacion.getFormulaId();
        LOG.info("Evaluando la fórmula {} (ticket {})", formulaId, evaluacion.getTicket());

        // 4.1: los reintentos y el límite de 20 s por intento ya los aplican los clientes (4.4).
        FormulaExternaDTO formula = materialesClient.obtenerFormula(formulaId);
        Configuracion configuracion = configuracionService.criteriosVigentes();
        LocalDate desde = calcularFechaDesde(configuracion);
        List<String> terminos = motorCoincidencias.terminosDeBusqueda(formula);

        // 4.2: búsqueda en la fuente externa y regla de coincidencia de HU-01.
        List<PatenteExternaDTO> candidatas =
                fuentePatentes.buscarPatentes(terminos, configuracion.getClasificaciones(), desde);
        List<PatenteExternaDTO> coincidencias = motorCoincidencias.filtrarConflictos(formula, candidatas);

        // 4.3: conflictos nuevos sin duplicar por fórmula y patente, y evento EVALUACION_AUTOMATICA en el historial.
        Map<String, Object> parametros = armarParametros(evaluacion, configuracion, desde, formula, terminos, candidatas);
        conflictoService.registrarNuevos(formula, USUARIO_SISTEMA, OrigenRevision.EVALUACION_AUTOMATICA,
                coincidencias, parametros);

        List<Conflicto> vigentes = conflictoService.vigentes(formulaId);
        evaluacion.setComponentes(formula.foto());
        evaluacion.setDictamen(vigentes.isEmpty() ? DICTAMEN_SIN_INFRACCION : DICTAMEN_INFRACCION);
        evaluacionRepository.save(evaluacion);
        LOG.info("Evaluación {} de {} lista: {} ({} conflictos vigentes)",
                evaluacion.getTicket(), formulaId, evaluacion.getDictamen(), vigentes.size());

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
}
