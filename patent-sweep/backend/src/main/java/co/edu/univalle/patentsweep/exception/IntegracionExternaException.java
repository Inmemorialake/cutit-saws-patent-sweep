package co.edu.univalle.patentsweep.exception;

/**
 * Una API externa rechazó la petición o devolvió un contenido ilegible. No se reintenta; el flujo
 * que inició la integración determina cómo se informa el error.
 */
public class IntegracionExternaException extends RuntimeException {

    public IntegracionExternaException(String mensaje, Throwable causa) {
        super(mensaje, causa);
    }

    public IntegracionExternaException(String mensaje) {
        super(mensaje);
    }
}
