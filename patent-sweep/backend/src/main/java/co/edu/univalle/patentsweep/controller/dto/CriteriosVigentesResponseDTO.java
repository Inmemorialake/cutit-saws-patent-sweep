package co.edu.univalle.patentsweep.controller.dto;

import com.fasterxml.jackson.annotation.JsonFormat;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.LocalDateTime;
import java.util.List;

/** Respuesta 200 de GET /api/v1/patentes/configuracion/criterios-busqueda (HU-11, criterio 2.1). */
public record CriteriosVigentesResponseDTO(
        @Schema(example = "[\"B27B 17/00\", \"B24D 3/00\"]")
        List<String> clasificaciones,
        @Schema(description = "Nulo cuando no se limita por fecha")
        RangoFechaRelativoDTO rangoFechaRelativo,
        FrecuenciaVigenteDTO frecuencia,
        @Schema(type = "string", example = "15/10/2026 10:30:00")
        @JsonFormat(pattern = "dd/MM/yyyy HH:mm:ss")
        LocalDateTime fechaVigencia,
        @Schema(example = "Criterios de búsqueda vigentes obtenidos correctamente")
        String mensaje) {
}
