package co.edu.univalle.patentsweep.exception;

import co.edu.univalle.patentsweep.controller.FichaConflictoController;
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

/**
 * Mensajes de error propios de HU-08 (PB 4). Solo aplica a la ficha del conflicto: los errores comunes se
 * delegan al {@link GlobalExceptionHandler} y el 500 usa el texto exacto del PB, con el detalle en el log.
 */
@Slf4j
@Order(Ordered.HIGHEST_PRECEDENCE)
@RestControllerAdvice(assignableTypes = FichaConflictoController.class)
public class FichaConflictoExceptionHandler {

    static final String MENSAJE_ERROR_INTERNO = "No fue posible obtener el detalle de la patente. Intente nuevamente";

    private final GlobalExceptionHandler general;

    public FichaConflictoExceptionHandler(GlobalExceptionHandler general) {
        this.general = general;
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<ProblemDetail> manejar(Exception ex) {
        if (ex instanceof ConstraintViolationException violacion) {
            return general.manejarConstraintViolation(violacion);
        }
        if (ex instanceof ConflictoNoEncontradoException noEncontrado) {
            return general.responder(HttpStatus.NOT_FOUND, "Recurso no encontrado", noEncontrado.getMessage());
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
        log.error("Error interno al consultar la ficha del conflicto", ex);
        return general.responder(HttpStatus.INTERNAL_SERVER_ERROR, "Error interno", MENSAJE_ERROR_INTERNO);
    }
}
