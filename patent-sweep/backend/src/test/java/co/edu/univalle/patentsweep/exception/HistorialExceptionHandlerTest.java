package co.edu.univalle.patentsweep.exception;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.resilience4j.circuitbreaker.CallNotPermittedException;
import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import jakarta.validation.ConstraintViolationException;
import java.util.Set;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

/** Mensajes exactos de HU-05 (PB 5) y delegación de los errores comunes al manejador global. */
class HistorialExceptionHandlerTest {

    private final HistorialExceptionHandler manejador = new HistorialExceptionHandler(new GlobalExceptionHandler());

    @BeforeEach
    void ponerTraceId() {
        MDC.put("traceId", "traza-historial");
    }

    @AfterEach
    void limpiarTraceId() {
        MDC.clear();
    }

    @Test
    @DisplayName("404: la fórmula no existe en Materiales")
    void deberiaDelegarLaFormulaNoEncontrada() {
        verificar(manejador.manejar(new FormulaNoEncontradaException()),
                HttpStatus.NOT_FOUND, "La fórmula consultada no fue encontrada");
    }

    @Test
    @DisplayName("400: una restricción de parámetro usa el mensaje de la violación")
    void deberiaDelegarLaViolacionDeRestricciones() {
        ConstraintViolationException ex = new ConstraintViolationException("no válido", Set.of());

        verificar(manejador.manejar(ex), HttpStatus.BAD_REQUEST, "Parámetro de consulta no válido");
    }

    @Test
    @DisplayName("400: pagina no numérica usa el mensaje del PB")
    void deberiaTraducirUnaPaginaNoNumerica() {
        MethodArgumentTypeMismatchException ex = new MethodArgumentTypeMismatchException(
                "abc", Integer.class, "pagina", null, null);

        verificar(manejador.manejar(ex), HttpStatus.BAD_REQUEST, "El número de página no es válido");
    }

    @Test
    @DisplayName("400: otro parámetro no numérico usa el mensaje genérico")
    void deberiaTraducirOtroParametroNoNumerico() {
        MethodArgumentTypeMismatchException ex = new MethodArgumentTypeMismatchException(
                "abc", Integer.class, "otro", null, null);

        verificar(manejador.manejar(ex), HttpStatus.BAD_REQUEST, "La solicitud no es válida");
    }

    @Test
    @DisplayName("403: el rol no tiene permisos")
    void deberiaDelegarElAccesoDenegado() {
        verificar(manejador.manejar(new AccessDeniedException("sin rol")),
                HttpStatus.FORBIDDEN, "No tiene permisos para realizar esta operación");
    }

    @Test
    @DisplayName("401: las credenciales son inválidas")
    void deberiaDelegarLasCredencialesInvalidas() {
        verificar(manejador.manejar(new BadCredentialsException("clave")),
                HttpStatus.UNAUTHORIZED, "Credenciales inválidas");
    }

    @Test
    @DisplayName("405: método HTTP no permitido")
    void deberiaDelegarElMetodoNoSoportado() {
        verificar(manejador.manejar(new HttpRequestMethodNotSupportedException("DELETE")),
                HttpStatus.METHOD_NOT_ALLOWED, "El método HTTP no está permitido para esta ruta");
    }

    @Test
    @DisplayName("503: Materiales no responde con el mensaje del PB")
    void deberiaTraducirElServicioNoDisponible() {
        verificar(manejador.manejar(new ServicioNoDisponibleException("timeout")),
                HttpStatus.SERVICE_UNAVAILABLE, "No fue posible verificar la fórmula. Intente nuevamente");
    }

    @Test
    @DisplayName("503: circuit breaker abierto con el mensaje del PB")
    void deberiaTraducirElCircuitBreakerAbierto() {
        CircuitBreaker abierto = CircuitBreaker.ofDefaults("materialesVerificacion");

        verificar(manejador.manejar(CallNotPermittedException.createCallNotPermittedException(abierto)),
                HttpStatus.SERVICE_UNAVAILABLE, "No fue posible verificar la fórmula. Intente nuevamente");
    }

    @Test
    @DisplayName("500: oculta los detalles internos con el mensaje del PB")
    void deberiaOcultarElErrorInterno() {
        ResponseEntity<ProblemDetail> respuesta = manejador.manejar(new IllegalStateException("detalle interno"));

        verificar(respuesta, HttpStatus.INTERNAL_SERVER_ERROR,
                "No fue posible obtener el historial. Intente nuevamente");
        assertThat(respuesta.getBody().getProperties()).containsEntry("traceId", "traza-historial");
    }

    private static void verificar(ResponseEntity<ProblemDetail> respuesta, HttpStatus estado, String detalle) {
        assertThat(respuesta.getStatusCode()).isEqualTo(estado);
        assertThat(respuesta.getBody()).isNotNull();
        assertThat(respuesta.getBody().getDetail()).isEqualTo(detalle);
        assertThat(respuesta.getBody().getTitle()).isNotBlank();
    }
}
