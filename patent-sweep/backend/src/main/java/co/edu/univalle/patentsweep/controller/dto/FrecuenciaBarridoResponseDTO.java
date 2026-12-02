package co.edu.univalle.patentsweep.controller.dto;

import com.fasterxml.jackson.annotation.JsonFormat;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.LocalDateTime;

/** Respuesta 200 de PUT /api/v1/patentes/configuracion/frecuencia (HU-06, criterio 3.1). */
public record FrecuenciaBarridoResponseDTO(
        @Schema(example = "12")
        int valorFrecuencia,
        @Schema(example = "HORAS")
        String unidadTiempo,
        @Schema(type = "string", example = "15/10/2026 10:30:00")
        @JsonFormat(pattern = "dd/MM/yyyy HH:mm:ss")
        LocalDateTime fechaActualizacion,
        @Schema(example = "Frecuencia de barrido actualizada correctamente")
        String mensaje) {
}
