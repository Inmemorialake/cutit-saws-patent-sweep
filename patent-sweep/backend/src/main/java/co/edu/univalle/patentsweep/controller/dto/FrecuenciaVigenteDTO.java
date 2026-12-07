package co.edu.univalle.patentsweep.controller.dto;

import io.swagger.v3.oas.annotations.media.Schema;

/** Frecuencia vigente del barrido dentro de la respuesta de HU-11 (criterio 2.4). */
public record FrecuenciaVigenteDTO(
        @Schema(example = "12")
        int valorFrecuencia,
        @Schema(example = "HORAS")
        String unidadTiempo) {
}
