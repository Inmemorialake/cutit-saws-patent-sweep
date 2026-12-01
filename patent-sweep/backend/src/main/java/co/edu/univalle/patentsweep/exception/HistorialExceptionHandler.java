package co.edu.univalle.patentsweep.exception;

import co.edu.univalle.patentsweep.controller.HistorialController;
import io.github.resilience4j.circuitbreaker.CallNotPermittedException;
import jakarta.validation.ConstraintViolationException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

/**
 * Mensajes de error propios de HU-05 (PB 5). Solo aplica a la consulta del historial: los 400 de
 * validación y el 404 de fórmula los delega al {@link GlobalExceptionHandler}; los 503 y 500 usan los
 * textos exactos del PB.
 */
@Slf4j
@Order(Ordered.HIGHEST_PRECEDENCE)
@RestControllerAdvice(assignableTypes = HistorialController.class)
public class HistorialExceptionHandler {

    static final String MENSAJE_PAGINA = "El número de página no es válido";
    static final String MENSAJE_SERVICIO_NO_DISPONIBLE = "No fue posible verificar la fórmula. Intente nuevamente";
    static final String MENSAJE_ERROR_INTERNO = "No fue posible obtener el historial. Intente nuevamente";

    private final GlobalExceptionHandler general;

    public HistorialExceptionHandler(GlobalExceptionHandler general) {
        this.general = general;
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<ProblemDetail> manejar(Exception ex) {
        if (ex instanceof ConstraintViolationException violacion) {
            return general.manejarConstraintViolation(violacion);
        }
        if (ex instanceof MethodArgumentTypeMismatchException noNumerica) {
            String detalle = "pagina".equals(noNumerica.getName()) ? MENSAJE_PAGINA : "La solicitud no es válida";
            return general.responder(HttpStatus.BAD_REQUEST, "Solicitud inválida", detalle);
        }
        if (ex instanceof FormulaNoEncontradaException noEncontrada) {
            return general.manejarFormulaNoEncontrada(noEncontrada);
        }
        if (ex instanceof AccessDeniedException denegado) {
            return general.manejarAccesoDenegado(denegado);
        }
        if (ex instanceof AuthenticationException credenciales) {
            return general.manejarCredenciales(credenciales);
        }
        if (ex instanceof HttpRequestMethodNotSupportedException metodo) {
            return general.manejarMetodoNoSoportado(metodo);
        }
        if (ex instanceof ServicioNoDisponibleException || ex instanceof CallNotPermittedException) {
            log.error("Materiales no disponible al consultar el historial: {}", ex.getMessage());
            return general.responder(HttpStatus.SERVICE_UNAVAILABLE, "Servicio no disponible",
                    MENSAJE_SERVICIO_NO_DISPONIBLE);
        }
        log.error("Error interno al consultar el historial de la fórmula", ex);
        return general.responder(HttpStatus.INTERNAL_SERVER_ERROR, "Error interno", MENSAJE_ERROR_INTERNO);
    }
}
