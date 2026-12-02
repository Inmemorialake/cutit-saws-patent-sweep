package co.edu.univalle.patentsweep.controller.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;

/** Respuesta 200 del listado consolidado de conflictos: una página de 20 ítems (PB HU-07, criterio 3.1). */
public record ListadoConflictosResponseDTO(
        @Schema(description = "Número de la página devuelta (desde 1)", example = "1")
        int pagina,
        @Schema(description = "Total de páginas con los filtros aplicados", example = "2")
        int totalPaginas,
        @Schema(description = "Total de conflictos que cumplen los filtros", example = "27")
        long totalConflictos,
        @Schema(description = "Conflictos de la página, del más reciente al más antiguo; vacío si no hay")
        List<ConflictoListadoDTO> conflictos,
        @Schema(description = "Mensaje descriptivo del resultado")
        String mensaje) {
}
