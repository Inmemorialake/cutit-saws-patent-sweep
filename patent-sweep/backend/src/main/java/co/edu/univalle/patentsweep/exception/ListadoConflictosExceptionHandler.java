package co.edu.univalle.patentsweep.exception;

import co.edu.univalle.patentsweep.controller.ConflictoController;
import io.github.resilience4j.circuitbreaker.CallNotPermittedException;
import jakarta.validation.ConstraintViolationException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authorization.AuthorizationDeniedException;

/**
 * Mensajes de error propios de HU-07 (PB 5): solo aplica al listado de conflictos. Igual que
 * {@link EstadoFormulaExceptionHandler}, captura {@link Exception} para dar el 500 del PB, así que los errores que
 * no son suyos (400 y 404) se delegan al {@link GlobalExceptionHandler}.
 */
@Slf4j
@Order(Ordered.HIGHEST_PRECEDENCE)
@RestControllerAdvice(assignableTypes = ConflictoController.class)
public class ListadoConflictosExceptionHandler {

    static final String MENSAJE_SERVICIO_NO_DISPONIBLE = "No fue posible verificar la fórmula. Intente nuevamente";
    static final String MENSAJE_ERROR_INTERNO = "No fue posible obtener el listado de conflictos";

    private final GlobalExceptionHandler general;

    public ListadoConflictosExceptionHandler(GlobalExceptionHandler general) {
        this.general = general;
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<ProblemDetail> manejar(Exception ex) {
        if (ex instanceof ConstraintViolationException violacion) {
            return general.manejarConstraintViolation(violacion);
        }
        if (ex instanceof FormulaNoEncontradaException noEncontrada) {
            return general.manejarFormulaNoEncontrada(noEncontrada);
        }
        if (ex instanceof AuthorizationDeniedException || ex instanceof AccessDeniedException) {
            return general.manejarAccesoDenegado(ex);
        }
        if (ex instanceof ServicioNoDisponibleException || ex instanceof CallNotPermittedException) {
            log.error("Materiales no disponible al listar los conflictos: {}", ex.getMessage());
            return general.responder(HttpStatus.SERVICE_UNAVAILABLE, "Servicio no disponible",
                    MENSAJE_SERVICIO_NO_DISPONIBLE);
        }
        log.error("Error interno al listar los conflictos", ex);
        return general.responder(HttpStatus.INTERNAL_SERVER_ERROR, "Error interno", MENSAJE_ERROR_INTERNO);
    }
}
