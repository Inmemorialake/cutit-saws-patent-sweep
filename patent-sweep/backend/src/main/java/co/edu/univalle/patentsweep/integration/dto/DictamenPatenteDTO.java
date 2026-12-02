package co.edu.univalle.patentsweep.integration.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import java.util.List;

/** Dictamen de evaluación enviado a Materiales/Fórmulas (PB HU-03, criterio 5). */
public record DictamenPatenteDTO(
        @JsonProperty("ticketEvaluacionId")
        String ticketEvaluacionId,
        @JsonProperty("resultado")
        String resultado,
        @JsonProperty("patentesEnConflicto")
        List<PatenteEnConflictoDTO> patentesEnConflicto) {

    /** Identificación y título del conflicto reportado a Materiales/Fórmulas. */
    public record PatenteEnConflictoDTO(
            @JsonProperty("conflictoId") String conflictoId,
            @JsonProperty("titulo") String titulo) {
    }

}
