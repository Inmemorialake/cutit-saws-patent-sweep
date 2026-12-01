package co.edu.univalle.patentsweep.controller.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;


/** Cuerpo de POST /api/v1/patentes/evaluar-formula (PB HU-03, criterio 1). */

public record EvaluacionRequestDTO(
        @Schema(description = "Código de la fórmula en Materiales/Fórmulas", example = "form-001")
        @NotBlank(message = EvaluacionRequestDTO.MENSAJE_FORMULA)
        @Pattern(regexp = "^form-\\d{3}$", message = EvaluacionRequestDTO.MENSAJE_FORMULA)
        String formulaId,

        @Schema(description = "Ticket que identifica la solicitud de evaluación", example = "tck-001")
        @NotBlank(message = EvaluacionRequestDTO.MENSAJE_TICKET)
        @Pattern(regexp = "^tck-\\d{3}$", message = EvaluacionRequestDTO.MENSAJE_TICKET)
        String ticketEvaluacionId) {

    public static final String MENSAJE_FORMULA =
            "El código de la fórmula es obligatorio y debe tener el formato form-NNN";
    public static final String MENSAJE_TICKET =
            "El ticketEvaluacionId es obligatorio y debe tener el formato tck-NNN";
}
