package co.edu.univalle.patentsweep.model.enums;

/** Estados de una evaluación de fórmula solicitada por Materiales/Fórmulas (PB HU-03, P17). */
public enum EstadoEvaluacion {
    /** Recibida y en procesamiento (o en espera de procesarse). */
    EN_PROCESO,
    /** Dictamen entregado a Materiales con 200 OK. */
    COMPLETADA,
    /** Evaluación terminada, pero el dictamen no se pudo entregar tras los reintentos (timeout o 5xx). */
    PENDIENTE_DE_ENVIO,
    /** No se pudo evaluar, o Materiales rechazó el dictamen (400, 404 o 409). No se reintenta. */
    FALLIDA
}
