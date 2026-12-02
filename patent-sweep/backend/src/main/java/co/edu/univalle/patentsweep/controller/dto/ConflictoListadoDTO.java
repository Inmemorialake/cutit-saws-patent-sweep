package co.edu.univalle.patentsweep.controller.dto;

import co.edu.univalle.patentsweep.model.enums.EstadoConflicto;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.LocalDateTime;

/** Fila del listado consolidado de conflictos (PB HU-07, criterio 3.1). */
public record ConflictoListadoDTO(
        @Schema(description = "Identificador del conflicto (6 dígitos)", example = "123456")
        String conflictoId,
        @Schema(description = "Código de la fórmula en conflicto", example = "form-001")
        String formulaId,
        @Schema(description = "Versión de la fórmula que se evaluó al detectar el conflicto", example = "2")
        String versionFormula,
        @Schema(description = "true si es la versión de la fórmula vista en su última revisión", example = "true")
        boolean esUltimaVersion,
        @Schema(description = "Código de la patente (PAT-NNNNNN)", example = "PAT-998822")
        String patenteId,
        @Schema(description = "Título de la patente (máximo 60 caracteres)",
                example = "Aleación para cadenas de corte")
        String tituloPatente,
        @Schema(description = "Estado del conflicto", example = "DETECTADO")
        EstadoConflicto estadoConflicto,
        @Schema(description = "Fecha y hora de detección (dd/mm/aaaa hh:mm:ss)", example = "15/10/2026 10:30:00",
                type = "string")
        LocalDateTime fechaDeteccion) {
}
