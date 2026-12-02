package co.edu.univalle.patentsweep.exception;

/**
 * Una API externa no respondió a tiempo o devolvió un error del servidor. Resilience4j la reintenta;
 * agotados los intentos, el flujo decide la respuesta o estado correspondiente.
 */
public class ServicioNoDisponibleException extends RuntimeException {

    public ServicioNoDisponibleException(String mensaje, Throwable causa) {
        super(mensaje, causa);
    }

    public ServicioNoDisponibleException(String mensaje) {
        super(mensaje);
    }
}
