package co.edu.univalle.patentsweep.exception;

import co.edu.univalle.patentsweep.controller.DescarteController;
import co.edu.univalle.patentsweep.controller.dto.DescarteRequestDTO;
import jakarta.validation.ConstraintViolationException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/**
 * Mensajes de error propios de HU-09 (PB 4 y 5). Solo aplica al descarte: los errores comunes se delegan al
 * {@link GlobalExceptionHandler} y el 500 usa el texto exacto del PB, con el detalle técnico en el log.
 */
@Slf4j
@Order(Ordered.HIGHEST_PRECEDENCE)
@RestControllerAdvice(assignableTypes = DescarteController.class)
public class DescarteExceptionHandler {

    static final String MENSAJE_ERROR_INTERNO = "No fue posible descartar el conflicto. Intente nuevamente";

    private final GlobalExceptionHandler general;

    public DescarteExceptionHandler(GlobalExceptionHandler general) {
        this.general = general;
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<ProblemDetail> manejar(Exception ex) {
        if (ex instanceof ConstraintViolationException violacion) {
            return general.manejarConstraintViolation(violacion);
        }
        if (ex instanceof MethodArgumentNotValidException invalido) {
            return general.manejarValidacion(invalido);
        }
        if (ex instanceof HttpMessageNotReadableException) {
            // PB 4.2: un cuerpo ausente o ilegible equivale a un motivo ausente.
            return general.responder(HttpStatus.BAD_REQUEST, "Solicitud inválida",
                    DescarteRequestDTO.MENSAJE_MINIMO);
        }
        if (ex instanceof ConflictoNoEncontradoException noEncontrado) {
            return general.responder(HttpStatus.NOT_FOUND, "Recurso no encontrado", noEncontrado.getMessage());
        }
        if (ex instanceof ConflictoYaDescartadoException yaDescartado) {
            return general.responder(HttpStatus.CONFLICT, "Conflicto de estado", yaDescartado.getMessage());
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
        log.error("Error interno al descartar el conflicto", ex);
        return general.responder(HttpStatus.INTERNAL_SERVER_ERROR, "Error interno", MENSAJE_ERROR_INTERNO);
    }
}
