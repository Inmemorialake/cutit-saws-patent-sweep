package co.edu.univalle.patentsweep.integration.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;
import java.util.List;

/**
 * Dictamen enviado a Materiales/Fórmulas (PB HU-03, criterio 5). Cuando viene de un barrido automático no hay
 * ticket de evaluación, el {@code origen} es BARRIDO_AUTOMATICO y {@code mensaje} lo explica; los campos nulos
 * no se envían.
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record DictamenPatenteDTO(
        @JsonProperty("ticketEvaluacionId")
        String ticketEvaluacionId,
        @JsonProperty("resultado")
        String resultado,
        @JsonProperty("patentesEnConflicto")
        List<PatenteEnConflictoDTO> patentesEnConflicto,
        @JsonProperty("origen")
        String origen,
        @JsonProperty("mensaje")
        String mensaje) {

    /** Dictamen de una evaluación con ticket (HU-03): sin origen ni mensaje. */
    public DictamenPatenteDTO(String ticketEvaluacionId, String resultado,
                              List<PatenteEnConflictoDTO> patentesEnConflicto) {
        this(ticketEvaluacionId, resultado, patentesEnConflicto, null, null);
    }

    /** Identificación y título del conflicto reportado a Materiales/Fórmulas. */
    public record PatenteEnConflictoDTO(
            @JsonProperty("conflictoId") String conflictoId,
            @JsonProperty("titulo") String titulo) {
    }

}
