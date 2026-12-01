package co.edu.univalle.patentsweep.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.doAnswer;

import co.edu.univalle.patentsweep.exception.FormulaNoEncontradaException;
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
import co.edu.univalle.patentsweep.model.Patente;
import co.edu.univalle.patentsweep.model.enums.EstadoEvaluacion;
import co.edu.univalle.patentsweep.model.enums.OrigenRevision;
import co.edu.univalle.patentsweep.model.enums.ResultadoRevision;
import co.edu.univalle.patentsweep.repository.EvaluacionFormulaRepository;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.mockito.ArgumentCaptor;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.slf4j.MDC;

@ExtendWith(MockitoExtension.class)
class EvaluacionProcesadorTest {

    private static final UUID ID = UUID.randomUUID();
    private static final List<String> TERMINOS = List.of("Níquel");
    private static final List<String> CLASIFICACIONES = List.of("B27B 17/00");

    @Mock
    private EvaluacionFormulaRepository evaluacionRepository;
    @Mock
    private MaterialesClient materialesClient;
    @Mock
    private FuentePatentesPort fuentePatentes;
    @Mock
    private MotorCoincidencias motorCoincidencias;
    @Mock
    private ConfiguracionService configuracionService;
    @Mock
    private ConflictoService conflictoService;

    @Mock
    private HistorialService historialService;

    private EvaluacionProcesador procesador;
    private EvaluacionFormula evaluacion;
    private final FormulaExternaDTO formula =
            new FormulaExternaDTO("form-001", "Aleación X", "Cadenas de corte", "2", "APROBADA", List.of());

    @BeforeEach
    void preparar() {
         procesador = new EvaluacionProcesador(evaluacionRepository, materialesClient, fuentePatentes,
            motorCoincidencias, configuracionService, conflictoService, historialService,
            Clock.fixed(Instant.parse("2026-10-15T15:30:00Z"), ZoneOffset.UTC));
        evaluacion = EvaluacionFormula.builder().evaluacionId(ID).formulaId("form-001").ticket("tck-001")
                .estado(EstadoEvaluacion.EN_PROCESO).fechaSolicitud(LocalDateTime.of(2026, 10, 15, 15, 0)).build();
    }

    @Test
    @DisplayName("Sin conflictos vigentes: dictamen SIN_INFRACCION y evento EVALUACION_AUTOMATICA como SISTEMA")
    void deberiaCalcularSinInfraccion() {
        prepararFlujo(List.of(), List.of());
        simularDictamenEntregado();

        procesador.procesar(ID, "traza-1");

        verify(conflictoService).registrarNuevos(eq(formula), eq("SISTEMA"),
                eq(OrigenRevision.EVALUACION_AUTOMATICA), eq(List.of()), anyMap());
        verify(evaluacionRepository, times(2)).save(evaluacion);
        assertThat(evaluacion.getDictamen()).isEqualTo("SIN_INFRACCION");
        assertThat(evaluacion.getComponentes()).containsEntry("codigo", "form-001").containsEntry("version", "2");
        assertThat(evaluacion.getEstado()).isEqualTo(EstadoEvaluacion.COMPLETADA);
        assertThat(evaluacion.getFechaFinalizacion()).isEqualTo(LocalDateTime.of(2026, 10, 15, 15, 30));
        assertThat(evaluacion.getIntentosCallback()).isEqualTo(1);
        ArgumentCaptor<DictamenPatenteDTO> dictamen = ArgumentCaptor.forClass(DictamenPatenteDTO.class);
        verify(materialesClient).enviarDictamen(dictamen.capture(), any(Runnable.class));
        assertThat(dictamen.getValue().formulaId()).isEqualTo("form-001");
        assertThat(dictamen.getValue().version()).isEqualTo("2");
        assertThat(dictamen.getValue().ticketEvaluacionId()).isEqualTo("tck-001");
        assertThat(dictamen.getValue().resultado()).isEqualTo("SIN_INFRACCION");
        assertThat(dictamen.getValue().patentesEnConflicto()).isEmpty();
        assertThat(dictamen.getValue().cantidadConflictos()).isZero();
        assertThat(dictamen.getValue().fechaEvaluacion()).isEqualTo(LocalDateTime.of(2026, 10, 15, 15, 30));
        assertThat(dictamen.getValue().traceId()).isEqualTo("traza-1");
        assertThat(MDC.get("traceId")).isNull();
    }

    @Test
    @DisplayName("Con conflictos vigentes: dictamen INFRACCION")
    void deberiaCalcularInfraccion() {
        Conflicto conflicto = Conflicto.builder().conflictoId(100001L)
                .patente(Patente.builder().codigoPatente("PAT-998822").titulo("Aleación").build()).build();
        prepararFlujo(List.of(mock(PatenteExternaDTO.class)), List.of(conflicto));
        simularDictamenEntregado();

        procesador.procesar(ID, "traza-1");

        assertThat(evaluacion.getDictamen()).isEqualTo("INFRACCION");
        ArgumentCaptor<DictamenPatenteDTO> dictamen = ArgumentCaptor.forClass(DictamenPatenteDTO.class);
        verify(materialesClient).enviarDictamen(dictamen.capture(), any(Runnable.class));
        assertThat(dictamen.getValue().patentesEnConflicto()).containsExactly("PAT-998822");
        assertThat(dictamen.getValue().cantidadConflictos()).isEqualTo(1);
        assertThat(evaluacion.getEstado()).isEqualTo(EstadoEvaluacion.COMPLETADA);
        verify(evaluacionRepository, times(2)).save(evaluacion);
    }

    @Test
    @DisplayName("Rechazo 4xx del dictamen marca FALLIDA, conserva el dictamen y no registra fallo técnico")
    void deberiaMarcarFallidaSiMaterialesRechazaElDictamen() {
        prepararFlujo(List.of(), List.of());
        doAnswer(invocacion -> {
            ((Runnable) invocacion.getArgument(1)).run();
            throw new IntegracionExternaException("HTTP 409");
        }).when(materialesClient).enviarDictamen(any(DictamenPatenteDTO.class), any(Runnable.class));

        procesador.procesar(ID, "traza-1");

        assertThat(evaluacion.getEstado()).isEqualTo(EstadoEvaluacion.FALLIDA);
        assertThat(evaluacion.getDictamen()).isEqualTo("SIN_INFRACCION");
        assertThat(evaluacion.getIntentosCallback()).isEqualTo(1);
        assertThat(evaluacion.getMensajeError()).isEqualTo("HTTP 409");
        verify(evaluacionRepository, times(2)).save(evaluacion);
        verify(historialService, never()).registrar(any(), any(), any(), any(), any(), any(), any(), any());
    }

    @Test
    @DisplayName("Timeout o 5xx persistente al enviar dictamen marca PENDIENTE_DE_ENVIO")
    void deberiaDejarPendienteElDictamenSiMaterialesNoResponde() {
        prepararFlujo(List.of(), List.of());
        doAnswer(invocacion -> {
            Runnable intento = invocacion.getArgument(1);
            intento.run();
            intento.run();
            intento.run();
            throw new ServicioNoDisponibleException("HTTP 500");
        }).when(materialesClient).enviarDictamen(any(DictamenPatenteDTO.class), any(Runnable.class));

        procesador.procesar(ID, "traza-1");

        assertThat(evaluacion.getEstado()).isEqualTo(EstadoEvaluacion.PENDIENTE_DE_ENVIO);
        assertThat(evaluacion.getDictamen()).isEqualTo("SIN_INFRACCION");
        assertThat(evaluacion.getIntentosCallback()).isEqualTo(3);
        assertThat(evaluacion.getMensajeError()).isEqualTo("HTTP 500");
        verify(evaluacionRepository, times(2)).save(evaluacion);
        verify(historialService, never()).registrar(any(), any(), any(), any(), any(), any(), any(), any());
    }

    @Test
    @DisplayName("Un error inesperado al enviar el dictamen marca FALLIDA y queda registrado")
    void deberiaMarcarFallidaAnteErrorInternoAlEnviarElDictamen() {
        prepararFlujo(List.of(), List.of());
        doAnswer(invocacion -> {
            ((Runnable) invocacion.getArgument(1)).run();
            throw new IllegalStateException("error interno");
        }).when(materialesClient).enviarDictamen(any(DictamenPatenteDTO.class), any(Runnable.class));

        procesador.procesar(ID, "traza-1");

        assertThat(evaluacion.getEstado()).isEqualTo(EstadoEvaluacion.FALLIDA);
        assertThat(evaluacion.getMensajeError()).isEqualTo("error interno");
        assertThat(evaluacion.getIntentosCallback()).isEqualTo(1);
        verify(evaluacionRepository, times(2)).save(evaluacion);
        verify(historialService, never()).registrar(any(), any(), any(), any(), any(), any(), any(), any());
    }

    @Test
    @DisplayName("Una evaluación que ya tiene dictamen no se procesa de nuevo")
    void deberiaOmitirUnaEvaluacionYaProcesada() {
        evaluacion.setEstado(EstadoEvaluacion.COMPLETADA);
        evaluacion.setDictamen("SIN_INFRACCION");
        when(evaluacionRepository.findById(ID)).thenReturn(Optional.of(evaluacion));

        procesador.procesar(ID, "traza-1");

        verify(materialesClient, never()).obtenerFormula(any());
        verify(evaluacionRepository, never()).save(any());
    }


    @Test
    @DisplayName("Materiales no responde tras los reintentos: FALLIDA, FALLO_TECNICO y sin dictamen")
    void deberiaMarcarFallidaSiMaterialesNoResponde() {
        when(evaluacionRepository.findById(ID)).thenReturn(Optional.of(evaluacion));
        when(materialesClient.obtenerFormula("form-001"))
                .thenThrow(new ServicioNoDisponibleException("Materiales caído"));

        procesador.procesar(ID, "traza-1");

        assertThat(evaluacion.getEstado()).isEqualTo(EstadoEvaluacion.FALLIDA);
        assertThat(evaluacion.getDictamen()).isNull();
        assertThat(evaluacion.getMensajeError()).isEqualTo("Materiales caído");
        assertThat(evaluacion.getFechaFinalizacion()).isEqualTo(LocalDateTime.of(2026, 10, 15, 15, 30));
        verify(evaluacionRepository).save(evaluacion);
        verify(historialService).registrar(eq("form-001"), eq("SIN_VERSION"), eq("SISTEMA"),
                eq(OrigenRevision.EVALUACION_AUTOMATICA), eq(ResultadoRevision.FALLO_TECNICO), anyMap(),
                eq("Materiales caído"), any(LocalDateTime.class));
        verify(conflictoService, never()).registrarNuevos(any(), any(), any(), any(), any());
        verify(materialesClient, never()).enviarDictamen(any(), any());
        assertThat(MDC.get("traceId")).isNull();
    }

    @Test
    @DisplayName("La fuente de patentes falla: FALLIDA y el evento lleva la versión de la fórmula")
    void deberiaMarcarFallidaSiLaFuenteFalla() {
        when(evaluacionRepository.findById(ID)).thenReturn(Optional.of(evaluacion));
        when(materialesClient.obtenerFormula("form-001")).thenReturn(formula);
        when(configuracionService.criteriosVigentes()).thenReturn(Configuracion.builder()
                .rangoCantidad(5).rangoUnidad("ANOS").clasificaciones(CLASIFICACIONES).build());
        when(motorCoincidencias.terminosDeBusqueda(formula)).thenReturn(TERMINOS);
        when(fuentePatentes.buscarPatentes(eq(TERMINOS), eq(CLASIFICACIONES), any(LocalDate.class)))
                .thenThrow(new ServicioNoDisponibleException("fuente caída"));

        procesador.procesar(ID, "traza-1");

        assertThat(evaluacion.getEstado()).isEqualTo(EstadoEvaluacion.FALLIDA);
        assertThat(evaluacion.getDictamen()).isNull();
        verify(historialService).registrar(eq("form-001"), eq("2"), eq("SISTEMA"),
                eq(OrigenRevision.EVALUACION_AUTOMATICA), eq(ResultadoRevision.FALLO_TECNICO), anyMap(),
                eq("fuente caída"), any(LocalDateTime.class));
        verify(conflictoService, never()).registrarNuevos(any(), any(), any(), any(), any());
        verify(materialesClient, never()).enviarDictamen(any(), any());
    }

    @Test
    @DisplayName("Una fórmula inexistente en Materiales también deja la evaluación FALLIDA")
    void deberiaMarcarFallidaSiLaFormulaNoExiste() {
        when(evaluacionRepository.findById(ID)).thenReturn(Optional.of(evaluacion));
        when(materialesClient.obtenerFormula("form-001")).thenThrow(new FormulaNoEncontradaException());

        procesador.procesar(ID, "traza-1");

        assertThat(evaluacion.getEstado()).isEqualTo(EstadoEvaluacion.FALLIDA);
        verify(historialService).registrar(eq("form-001"), eq("SIN_VERSION"), eq("SISTEMA"),
                eq(OrigenRevision.EVALUACION_AUTOMATICA), eq(ResultadoRevision.FALLO_TECNICO), anyMap(),
                any(), any(LocalDateTime.class));
    }

    @Test
    @DisplayName("Si el historial falla, la evaluación igual queda FALLIDA")
    void deberiaMarcarFallidaAunqueFalleElHistorial() {
        when(evaluacionRepository.findById(ID)).thenReturn(Optional.of(evaluacion));
        when(materialesClient.obtenerFormula("form-001")).thenThrow(new ServicioNoDisponibleException("caído"));
        when(historialService.registrar(any(), any(), any(), any(), any(), any(), any(), any()))
                .thenThrow(new IllegalStateException("base caída"));

        procesador.procesar(ID, "traza-1");

        assertThat(evaluacion.getEstado()).isEqualTo(EstadoEvaluacion.FALLIDA);
        verify(evaluacionRepository).save(evaluacion);
    }

    private void prepararFlujo(List<PatenteExternaDTO> coincidencias, List<Conflicto> vigentes) {
        when(evaluacionRepository.findById(ID)).thenReturn(Optional.of(evaluacion));
        when(materialesClient.obtenerFormula("form-001")).thenReturn(formula);
        when(configuracionService.criteriosVigentes()).thenReturn(Configuracion.builder()
                .rangoCantidad(5).rangoUnidad("ANOS").clasificaciones(CLASIFICACIONES).build());
        when(motorCoincidencias.terminosDeBusqueda(formula)).thenReturn(TERMINOS);
        when(fuentePatentes.buscarPatentes(eq(TERMINOS), eq(CLASIFICACIONES), any(LocalDate.class)))
                .thenReturn(List.of());
        when(motorCoincidencias.filtrarConflictos(formula, List.of())).thenReturn(coincidencias);
        when(conflictoService.vigentes("form-001")).thenReturn(vigentes);
    }

    private void simularDictamenEntregado() {
        doAnswer(invocacion -> {
            ((Runnable) invocacion.getArgument(1)).run();
            return null;
        }).when(materialesClient).enviarDictamen(any(DictamenPatenteDTO.class), any(Runnable.class));
    }
}
