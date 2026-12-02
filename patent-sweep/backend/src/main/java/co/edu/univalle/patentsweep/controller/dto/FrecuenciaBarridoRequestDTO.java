package co.edu.univalle.patentsweep.controller.dto;

import com.fasterxml.jackson.databind.JsonNode;
import io.swagger.v3.oas.annotations.media.Schema;

/**
 * Cuerpo de PUT /api/v1/patentes/configuracion/frecuencia (HU-06).
 *
 * <p>{@code valorFrecuencia} llega como {@link JsonNode} para que el servicio distinga un valor ausente de uno que
 * no es entero (decimales, texto) y responda con el mensaje del PB: con {@code Integer}, Jackson convertiría 12.5
 * en 12 sin avisar y un texto daría un error genérico de cuerpo ilegible.
 */
public record FrecuenciaBarridoRequestDTO(
        @Schema(type = "integer", description = "Entero positivo; HORAS 1–720, DIAS 1–30, SEMANAS 1–4",
                example = "12")
        JsonNode valorFrecuencia,
        @Schema(description = "Unidad de tiempo", allowableValues = {"HORAS", "DIAS", "SEMANAS"}, example = "HORAS")
        String unidadTiempo) {
}
