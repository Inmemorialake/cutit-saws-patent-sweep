package co.edu.univalle.patentsweep.controller.dto;

import io.swagger.v3.oas.annotations.media.Schema;

/** Respuesta 202: la evaluación quedó recibida y se procesa en segundo plano (PB HU-03, criterio 2). */

public record EvaluacionResponseDTO(
        @Schema(example = "form-001") String formulaId,
        @Schema(example = "tck-001") String ticketEvaluacionId,
        @Schema(example = "Evaluación recibida y en proceso") String mensaje)  {
    
}
