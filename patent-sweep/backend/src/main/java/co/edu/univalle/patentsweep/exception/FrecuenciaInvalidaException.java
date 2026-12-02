package co.edu.univalle.patentsweep.exception;

/** La frecuencia del barrido incumple las reglas de HU-06 (criterio 4); se responde 400 con el mensaje del PB. */
public class FrecuenciaInvalidaException extends RuntimeException {

    public FrecuenciaInvalidaException(String message) {
        super(message);
    }
}
