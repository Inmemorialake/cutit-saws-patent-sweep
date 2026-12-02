package co.edu.univalle.patentsweep.controller.dto;

import co.edu.univalle.patentsweep.model.enums.OrigenRevision;
import co.edu.univalle.patentsweep.model.enums.ResultadoRevision;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.LocalDateTime;

/** Evento del historial de auditoría de una fórmula (PB HU-05). */
public record EventoHistorialDTO(
        @Schema(description = "Fecha y hora del evento", example = "15/10/2026 10:30:00")
        LocalDateTime fechaEvento,
        @Schema(description = "Origen de la revisión", example = "BARRIDO_AUTOMATICO")
        OrigenRevision tipoOrigen,
        @Schema(description = "Resultado de la revisión", example = "CON_CONFLICTO")
        ResultadoRevision resultado,
        @Schema(description = "Usuario que ejecutó la revisión; SISTEMA en los orígenes automáticos",
                example = "SISTEMA")
        String usuarioResponsable) {
}
