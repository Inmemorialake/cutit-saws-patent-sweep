package co.edu.univalle.patentsweep.exception;

/** El conflicto ya estaba DESCARTADO: el descarte no se repite ni se revierte (PB HU-09, 5.2: HTTP 409). */
public class ConflictoYaDescartadoException extends RuntimeException {

    public ConflictoYaDescartadoException() {
        super("El conflicto ya fue descartado previamente");
    }
}
