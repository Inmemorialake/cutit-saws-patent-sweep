package co.edu.univalle.patentsweep.integration.dto;

import java.util.List;

/** Dictamen de evaluación enviado a Materiales/Fórmulas (PB HU-03, criterio 5). */
public record DictamenPatenteDTO(
        String ticketEvaluacionId,
        String resultado,
        List<PatenteEnConflictoDTO> patentesEnConflicto) {

    /** Identificación y título del conflicto reportado a Materiales/Fórmulas. */
    public record PatenteEnConflictoDTO(String conflictoId, String titulo) {
    }
}
