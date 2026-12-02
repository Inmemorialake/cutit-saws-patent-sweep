package co.edu.univalle.patentsweep.controller.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;

/** Respuesta paginada del historial de auditoría de una fórmula (PB HU-05). */
public record HistorialResponseDTO(
        @Schema(description = "Código de la fórmula consultada", example = "form-001")
        String formulaId,
        @Schema(description = "Página devuelta", example = "1")
        int pagina,
        @Schema(description = "Total de páginas del historial", example = "3")
        int totalPaginas,
        @Schema(description = "Total de eventos registrados para la fórmula", example = "45")
        long totalEventos,
        @Schema(description = "Eventos de la página, ordenados por fecha descendente")
        List<EventoHistorialDTO> eventos,
        @Schema(description = "Mensaje descriptivo de la consulta")
        String mensaje) {
}
