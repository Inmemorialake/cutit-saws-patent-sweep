package co.edu.univalle.patentsweep.controller.dto;

import co.edu.univalle.patentsweep.model.enums.EstadoConflicto;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.LocalDateTime;

/** Respuesta del descarte de un conflicto (PB HU-09, 3.1). */
public record DescarteResponseDTO(
        @Schema(description = "Identificador del conflicto (6 dígitos)", example = "123456")
        String conflictoId,
        @Schema(description = "Estado del conflicto tras el descarte", example = "DESCARTADO")
        EstadoConflicto estadoConflicto,
        @Schema(description = "Usuario que descartó el conflicto (tomado del token)", example = "jperez")
        String usuarioDescarte,
        @Schema(description = "Fecha y hora del descarte", example = "15/10/2026 10:30:00", type = "string")
        LocalDateTime fechaDescarte,
        @Schema(description = "Mensaje del resultado", example = "Conflicto descartado correctamente")
        String mensaje) {
}
