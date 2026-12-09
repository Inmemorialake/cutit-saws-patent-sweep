package co.edu.univalle.patentsweep.exception;

import io.github.resilience4j.circuitbreaker.CallNotPermittedException;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.ConstraintViolationException;
import lombok.extern.slf4j.Slf4j;
import org.slf4j.MDC;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.validation.FieldError;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.servlet.resource.NoResourceFoundException;
import org.springframework.security.authorization.AuthorizationDeniedException;

/** Convierte cada excepción en un ProblemDetail (RFC 9457) con traceId (P07, P19). */
@Slf4j
@RestControllerAdvice
public class GlobalExceptionHandler {

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ProblemDetail> manejarValidacion(MethodArgumentNotValidException ex) {
        String detalle = ex.getBindingResult().getFieldErrors().stream()
                .findFirst()
                .map(FieldError::getDefaultMessage)
                .orElse("La solicitud no es válida");
        return responder(HttpStatus.BAD_REQUEST, "Solicitud inválida", detalle);
    }

    @ExceptionHandler(ConstraintViolationException.class)
    public ResponseEntity<ProblemDetail> manejarConstraintViolation(ConstraintViolationException ex) {
        String detalle = ex.getConstraintViolations().stream()
                .findFirst()
                .map(ConstraintViolation::getMessage)
                .orElse("Parámetro de consulta no válido");
        return responder(HttpStatus.BAD_REQUEST, "Solicitud inválida", detalle);
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<ProblemDetail> manejarCuerpoIlegible(HttpMessageNotReadableException ex) {
        return responder(HttpStatus.BAD_REQUEST, "Solicitud inválida",
                "El cuerpo de la petición no es válido");
    }

    @ExceptionHandler(FormulaNoEncontradaException.class)
    public ResponseEntity<ProblemDetail> manejarFormulaNoEncontrada(FormulaNoEncontradaException ex) {
        return responder(HttpStatus.NOT_FOUND, "Recurso no encontrado", ex.getMessage());
    }

    @ExceptionHandler(FormulaDescontinuadaException.class)
    public ResponseEntity<ProblemDetail> manejarFormulaDescontinuada(FormulaDescontinuadaException ex) {
        return responder(HttpStatus.CONFLICT, "Conflicto de estado", ex.getMessage());
    }

    @ExceptionHandler(EvaluacionDuplicadaException.class)
    public ResponseEntity<ProblemDetail> manejarEvaluacionDuplicada(EvaluacionDuplicadaException ex) {
        return responder(HttpStatus.CONFLICT, "Conflicto de estado", ex.getMessage());
    }

    /** PB HU-03, 3.4: el detalle técnico va al log (con traceId) y el cliente solo ve el mensaje del PB. */
    @ExceptionHandler(EvaluacionNoRecibidaException.class)
    public ResponseEntity<ProblemDetail> manejarEvaluacionNoRecibida(EvaluacionNoRecibidaException ex) {
        log.error("No fue posible registrar la solicitud de evaluación", ex);
        return responder(HttpStatus.INTERNAL_SERVER_ERROR, "Error interno", ex.getMessage());
    }


    @ExceptionHandler({ServicioNoDisponibleException.class, CallNotPermittedException.class})
    public ResponseEntity<ProblemDetail> manejarServicioNoDisponible(RuntimeException ex) {
        log.error("Servicio externo no disponible: {}", ex.getMessage());
        return responder(HttpStatus.SERVICE_UNAVAILABLE, "Servicio no disponible",
                "No fue posible realizar la consulta. Intente nuevamente");
    }

    /** Una ruta inexistente (por ejemplo, la antigua /buscar-conflictos) es un 404, no un error interno. */
    @ExceptionHandler(NoResourceFoundException.class)
    public ResponseEntity<ProblemDetail> manejarRutaInexistente(NoResourceFoundException ex) {
        return responder(HttpStatus.NOT_FOUND, "Recurso no encontrado", "La ruta solicitada no existe");
    }

    @ExceptionHandler(HttpRequestMethodNotSupportedException.class)
    public ResponseEntity<ProblemDetail> manejarMetodoNoSoportado(HttpRequestMethodNotSupportedException ex) {
        return responder(HttpStatus.METHOD_NOT_ALLOWED, "Método no permitido",
                "El método HTTP no está permitido para esta ruta");
    }

    @ExceptionHandler(AuthenticationException.class)
    public ResponseEntity<ProblemDetail> manejarCredenciales(AuthenticationException ex) {
        return responder(HttpStatus.UNAUTHORIZED, "No autenticado", "Credenciales inválidas");
    }

    @ExceptionHandler({AuthorizationDeniedException.class, AccessDeniedException.class})
    public ResponseEntity<ProblemDetail> manejarAccesoDenegado(Exception ex) {
        return responder(HttpStatus.FORBIDDEN, "Acceso denegado",
                "No tiene permisos para realizar esta operación");
    }

    @ExceptionHandler(CriteriosBusquedaInvalidosException.class)
    public ResponseEntity<ProblemDetail> manejarCriteriosInvalidos(CriteriosBusquedaInvalidosException ex) {
        return responder(HttpStatus.BAD_REQUEST, "Solicitud inválida", ex.getMessage());
    }

    @ExceptionHandler(FrecuenciaInvalidaException.class)
    public ResponseEntity<ProblemDetail> manejarFrecuenciaInvalida(FrecuenciaInvalidaException ex) {
        return responder(HttpStatus.BAD_REQUEST, "Solicitud inválida", ex.getMessage());
    }

    /** HU-06 y HU-10, criterio 5: el detalle técnico va al log con traceId y el cliente ve el mensaje del PB. */
    @ExceptionHandler(PersistenciaConfiguracionException.class)
    public ResponseEntity<ProblemDetail> manejarFalloPersistenciaConfiguracion(PersistenciaConfiguracionException ex) {
        log.error("Error al persistir la configuración del barrido: {}", ex.getMessage(), ex);
        return responder(HttpStatus.INTERNAL_SERVER_ERROR, "Error interno del servidor", ex.getMessage());
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<ProblemDetail> manejarErrorInterno(Exception ex) {
        log.error("Error interno no controlado", ex);
        return responder(HttpStatus.INTERNAL_SERVER_ERROR, "Error interno",
                "No fue posible procesar la solicitud. Intente nuevamente");
    }

    ResponseEntity<ProblemDetail> responder(HttpStatus estado, String titulo, String detalle) {
        ProblemDetail problema = ProblemDetail.forStatusAndDetail(estado, detalle);
        problema.setTitle(titulo);
        problema.setProperty("traceId", MDC.get("traceId"));
        return ResponseEntity.status(estado).body(problema);
    }
}
