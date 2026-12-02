package co.edu.univalle.patentsweep.exception;

public class EvaluacionDuplicadaException extends RuntimeException {

     public EvaluacionDuplicadaException() {
        super("La evaluación para este ticket ya fue recibida");
    }
    
}
