package co.edu.univalle.patentsweep.service;

import co.edu.univalle.patentsweep.integration.dto.FormulaExternaDTO;
import co.edu.univalle.patentsweep.integration.dto.PatenteExternaDTO;
import co.edu.univalle.patentsweep.model.Conflicto;
import co.edu.univalle.patentsweep.model.Patente;
import co.edu.univalle.patentsweep.model.RevisionFormula;
import co.edu.univalle.patentsweep.model.enums.EstadoConflicto;
import co.edu.univalle.patentsweep.model.enums.OrigenRevision;
import co.edu.univalle.patentsweep.model.enums.ResultadoRevision;
import co.edu.univalle.patentsweep.repository.ConflictoRepository;
import co.edu.univalle.patentsweep.repository.PatenteRepository;
import co.edu.univalle.patentsweep.service.event.ConflictoDetectadoEvent;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Registro idempotente de conflictos por pareja fórmula-patente (P13, ADR-009). */
@Service
public class ConflictoService {

    private static final String FUENTE_EXTERNA = "FUENTE_EXTERNA";

    private final PatenteRepository patenteRepository;
    private final ConflictoRepository conflictoRepository;
    private final HistorialService historialService;
    private final ApplicationEventPublisher publicador;
    private final Clock reloj;

    public ConflictoService(PatenteRepository patenteRepository, ConflictoRepository conflictoRepository,
                            HistorialService historialService, ApplicationEventPublisher publicador, Clock reloj) {
        this.patenteRepository = patenteRepository;
        this.conflictoRepository = conflictoRepository;
        this.historialService = historialService;
        this.publicador = publicador;
        this.reloj = reloj;
    }

    @Transactional
    public List<Conflicto> registrarNuevos(FormulaExternaDTO formulaExterna, String username,
                                            List<PatenteExternaDTO> coincidencias,
                                            Map<String, Object> parametros) {
        return registrarNuevos(formulaExterna, username, OrigenRevision.BUSQUEDA_MANUAL, coincidencias, parametros);
    }

    @Transactional
    public List<Conflicto> registrarNuevos(FormulaExternaDTO formulaExterna, String username,
                                            OrigenRevision origen, List<PatenteExternaDTO> coincidencias,
                                            Map<String, Object> parametros) {
        String formulaId = formulaExterna.codigo();
        String version = formulaExterna.versionRegistrada();
        LocalDateTime ahora = LocalDateTime.now(reloj);

        EstadoCoincidencias estadoCoincidencias = resolverCoincidencias(formulaId, coincidencias);

        // PB 6.3: CON_CONFLICTO solo si queda al menos un conflicto vigente (DETECTADO), nuevo o previo.
        boolean hayNuevos = estadoCoincidencias.existentes().stream().anyMatch(Optional::isEmpty);
        boolean hayVigentes = conflictoRepository.countByFormulaIdAndEstado(formulaId, EstadoConflicto.DETECTADO) > 0;
        ResultadoRevision resultado = hayNuevos || hayVigentes
                ? ResultadoRevision.CON_CONFLICTO : ResultadoRevision.SIN_CONFLICTO;
        RevisionFormula revision = historialService.registrar(formulaId, version, username,
                origen, resultado, parametros, null, ahora);

        return persistirConflictos(formulaId, version, ahora, revision, estadoCoincidencias);
    }

    private EstadoCoincidencias resolverCoincidencias(String formulaId, List<PatenteExternaDTO> coincidencias) {
        List<Patente> patentes = new ArrayList<>(coincidencias.size());
        List<Optional<Conflicto>> existentes = new ArrayList<>(coincidencias.size());
        for (PatenteExternaDTO coincidencia : coincidencias) {
            Optional<Patente> guardada = patenteRepository.findByCodigoPatente(coincidencia.patenteId());
            Patente patente = guardada.orElseGet(() -> patenteRepository.save(aPatente(coincidencia)));
            patentes.add(patente);
            existentes.add(guardada.flatMap(p -> conflictoRepository
                    .findByFormulaIdAndPatente_PatenteId(formulaId, p.getPatenteId())));
        }
        return new EstadoCoincidencias(patentes, existentes);
    }

    private List<Conflicto> persistirConflictos(String formulaId, String version, LocalDateTime ahora,
                                                RevisionFormula revision, EstadoCoincidencias estado) {
        List<Conflicto> conflictos = new ArrayList<>(estado.patentes().size());
        for (int i = 0; i < estado.patentes().size(); i++) {
            Optional<Conflicto> existente = estado.existentes().get(i);
            if (existente.isPresent()) {
                conflictos.add(existente.get());
            } else {
                Conflicto nuevo = conflictoRepository.save(Conflicto.builder()
                        .revision(revision)
                        .formulaId(formulaId)
                        .patente(estado.patentes().get(i))
                        .versionFormula(version)
                        .estado(EstadoConflicto.DETECTADO)
                        .fechaDeteccion(ahora)
                        .build());
                conflictos.add(nuevo);
                publicador.publishEvent(new ConflictoDetectadoEvent(
                        nuevo.getConflictoId(), formulaId, estado.patentes().get(i).getCodigoPatente()));
            }
        }
        return conflictos;
    }


    /** Conflictos de la fórmula que siguen en estado DETECTADO (base del dictamen de HU-03). */
    @Transactional(readOnly = true)
    public List<Conflicto> vigentes(String formulaId) {
        return conflictoRepository.findByFormulaIdAndEstadoOrderByFechaDeteccionDesc(
                formulaId, EstadoConflicto.DETECTADO);
    }

    private static Patente aPatente(PatenteExternaDTO dto) {
        return Patente.builder()
                .codigoPatente(dto.patenteId())
                .titulo(dto.tituloPatente())
                .tipoProducto(dto.tipoProducto())
                .resumen(dto.resumen())
                .reivindicaciones(formatearReivindicaciones(dto.reivindicaciones()))
                .fechaSolicitud(dto.fechaSolicitud())
                .fechaConcesion(dto.fechaConcesion())
                .fechaVencimiento(dto.fechaVencimiento())
                .jurisdiccion(dto.jurisdiccion())
                .estadoVigencia(dto.estadoPatente())
                .fuente(FUENTE_EXTERNA)
                .build();
    }

    private static String formatearReivindicaciones(List<String> reivindicaciones) {
        return reivindicaciones == null ? null : String.join("\n", reivindicaciones);
    }

    private record EstadoCoincidencias(List<Patente> patentes, List<Optional<Conflicto>> existentes) {
    }
}
