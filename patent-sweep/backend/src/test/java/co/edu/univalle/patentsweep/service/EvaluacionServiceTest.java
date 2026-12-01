package co.edu.univalle.patentsweep.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;


import co.edu.univalle.patentsweep.exception.EvaluacionDuplicadaException;
import co.edu.univalle.patentsweep.exception.EvaluacionNoRecibidaException;
import co.edu.univalle.patentsweep.model.EvaluacionFormula;
import co.edu.univalle.patentsweep.model.enums.EstadoEvaluacion;
import co.edu.univalle.patentsweep.repository.EvaluacionFormulaRepository;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.core.task.TaskRejectedException;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.dao.DataIntegrityViolationException;
import java.util.UUID;

@ExtendWith(MockitoExtension.class)
class EvaluacionServiceTest {

    private static final Instant AHORA = Instant.parse("2026-10-15T15:30:00Z");

    @Mock
    private EvaluacionProcesador procesador;

    @Mock
    private EvaluacionFormulaRepository repositorio;

    private EvaluacionService servicio;

    @BeforeEach
    void preparar() {
        servicio = new EvaluacionService(repositorio, procesador, Clock.fixed(AHORA, ZoneOffset.UTC));
    }


    @Test
    @DisplayName("Registra la solicitud en EN_PROCESO con la fecha de recepción")
    void deberiaRegistrarLaEvaluacionEnProceso() {
        when(repositorio.existsByTicket("tck-001")).thenReturn(false);
        when(repositorio.saveAndFlush(any(EvaluacionFormula.class))).thenAnswer(i -> i.getArgument(0));

        EvaluacionFormula evaluacion = servicio.recibir("form-001", "tck-001");

        assertThat(evaluacion.getEvaluacionId()).isNotNull();
        assertThat(evaluacion.getFormulaId()).isEqualTo("form-001");
        assertThat(evaluacion.getTicket()).isEqualTo("tck-001");
        assertThat(evaluacion.getEstado()).isEqualTo(EstadoEvaluacion.EN_PROCESO);
        assertThat(evaluacion.getFechaSolicitud()).isEqualTo(LocalDateTime.of(2026, 10, 15, 15, 30));
        assertThat(evaluacion.getIntentosCallback()).isZero();

        verify(procesador).procesar(eq(evaluacion.getEvaluacionId()), any());
    }

    @Test
    @DisplayName("409: un ticket ya recibido no se registra de nuevo")
    void deberiaRechazarUnTicketDuplicado() {
        when(repositorio.existsByTicket("tck-001")).thenReturn(true);

        assertThatThrownBy(() -> servicio.recibir("form-001", "tck-001"))
                .isInstanceOf(EvaluacionDuplicadaException.class)
                .hasMessage("La evaluación para este ticket ya fue recibida");
        verify(procesador, never()).procesar(any(), any());
    }

    @Test
    @DisplayName("409: dos peticiones simultáneas con el mismo ticket; la segunda choca con el UNIQUE")
    void deberiaResponderDuplicadoCuandoLaBaseRechazaElTicket() {
        when(repositorio.existsByTicket("tck-001")).thenReturn(false, true);
        when(repositorio.saveAndFlush(any(EvaluacionFormula.class)))
                .thenThrow(new DataIntegrityViolationException("uq ticket"));

        assertThatThrownBy(() -> servicio.recibir("form-001", "tck-001"))
                .isInstanceOf(EvaluacionDuplicadaException.class);
    }

    @Test
    @DisplayName("500: una violación de integridad que no es de ticket repetido")
    void deberiaResponderErrorSiLaViolacionNoEsDeTicket() {
        when(repositorio.existsByTicket("tck-001")).thenReturn(false, false);
        when(repositorio.saveAndFlush(any(EvaluacionFormula.class)))
                .thenThrow(new DataIntegrityViolationException("otra restricción"));

        assertThatThrownBy(() -> servicio.recibir("form-001", "tck-001"))
                .isInstanceOf(EvaluacionNoRecibidaException.class)
                .hasMessage("No fue posible recibir la solicitud de evaluación");
    }

    @Test
    @DisplayName("500: la base de datos no responde")
    void deberiaResponderErrorSiLaBaseDeDatosFalla() {
        when(repositorio.existsByTicket("tck-001")).thenThrow(new DataAccessResourceFailureException("sin conexión"));

        assertThatThrownBy(() -> servicio.recibir("form-001", "tck-001"))
                .isInstanceOf(EvaluacionNoRecibidaException.class)
                .hasCauseInstanceOf(DataAccessResourceFailureException.class);
    }

    @Test
    @DisplayName("500: la cola está llena; la solicitud se retira y Materiales puede reintentar")
    void deberiaRetirarLaSolicitudSiNoHayCapacidad() {
        when(repositorio.existsByTicket("tck-001")).thenReturn(false);
        when(repositorio.saveAndFlush(any(EvaluacionFormula.class))).thenAnswer(i -> i.getArgument(0));
        doThrow(new TaskRejectedException("cola llena")).when(procesador).procesar(any(), any());

        assertThatThrownBy(() -> servicio.recibir("form-001", "tck-001"))
                .isInstanceOf(EvaluacionNoRecibidaException.class)
                .hasMessage("No fue posible recibir la solicitud de evaluación")
                .hasCauseInstanceOf(TaskRejectedException.class);
        verify(repositorio).deleteById(any(UUID.class));
    }

}
