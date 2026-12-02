package co.edu.univalle.patentsweep.exception;

/** El conflicto no existe en la base de datos de Patent Sweep (PB HU-09, 5.1: HTTP 404). */
public class ConflictoNoEncontradoException extends RuntimeException {

    public ConflictoNoEncontradoException() {
        super("El conflicto consultado no fue encontrado");
    }
}
