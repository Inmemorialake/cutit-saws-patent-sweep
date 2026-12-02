package co.edu.univalle.patentsweep.exception;

public class EvaluacionNoRecibidaException extends RuntimeException {

    public EvaluacionNoRecibidaException(Throwable causa) {
        super("No fue posible recibir la solicitud de evaluación", causa);
    }
    
}
