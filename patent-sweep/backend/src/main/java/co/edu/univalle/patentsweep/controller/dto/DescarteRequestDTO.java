package co.edu.univalle.patentsweep.controller.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Cuerpo del descarte de un conflicto (PB HU-09, 2.2). Los espacios de los extremos no cuentan. */
public record DescarteRequestDTO(
        @Schema(description = "Justificación del falso positivo (10 a 500 caracteres)",
                example = "La patente protege una aleación con titanio, que la fórmula no usa.")
        @NotBlank(message = DescarteRequestDTO.MENSAJE_MINIMO)
        @Size.List({
            @Size(min = DescarteRequestDTO.MINIMO, message = DescarteRequestDTO.MENSAJE_MINIMO),
            @Size(max = DescarteRequestDTO.MAXIMO, message = DescarteRequestDTO.MENSAJE_MAXIMO)
        })
        String motivoDescarte) {

    public static final int MINIMO = 10;
    public static final int MAXIMO = 500;
    public static final String MENSAJE_MINIMO =
            "El motivo de descarte es obligatorio y debe tener al menos 10 caracteres";
    public static final String MENSAJE_MAXIMO = "El motivo de descarte no puede superar los 500 caracteres";

    public DescarteRequestDTO {
        motivoDescarte = motivoDescarte == null ? null : motivoDescarte.strip();
    }
}
