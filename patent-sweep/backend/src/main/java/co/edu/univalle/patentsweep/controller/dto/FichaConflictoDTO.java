package co.edu.univalle.patentsweep.controller.dto;

import co.edu.univalle.patentsweep.model.enums.EstadoConflicto;
import co.edu.univalle.patentsweep.model.enums.EstadoVigenciaPatente;
import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

/** Ficha técnica de la patente en conflicto (PB HU-08, 3.1). Los datos del descarte solo vienen si está DESCARTADO. */
public record FichaConflictoDTO(
        @Schema(description = "Identificador del conflicto (6 dígitos)", example = "123456")
        String conflictoId,
        @Schema(description = "Código de la fórmula", example = "form-001")
        String formulaId,
        @Schema(description = "Versión de la fórmula cuando se detectó el conflicto", example = "2")
        String versionFormula,
        @Schema(description = "Código de la patente", example = "PAT-998822")
        String patenteId,
        @Schema(description = "Título de la patente (máximo 60 caracteres)", example = "Aleación para cadenas de corte")
        String tituloPatente,
        @Schema(description = "Tipo de producto que protege la patente", example = "Aleación metálica")
        String tipoProducto,
        @Schema(description = "Vigencia de la patente", example = "CONCEDIDA")
        EstadoVigenciaPatente estadoPatente,
        @Schema(description = "Estado del conflicto", example = "DETECTADO")
        EstadoConflicto estadoConflicto,
        @Schema(description = "Fecha y hora de detección", example = "15/10/2026 10:30:00", type = "string")
        LocalDateTime fechaDeteccion,
        @Schema(description = "Fecha de solicitud de la patente", example = "10/03/2018", type = "string")
        LocalDate fechaSolicitud,
        @Schema(description = "Fecha de concesión de la patente", example = "22/06/2020", type = "string")
        LocalDate fechaConcesion,
        @Schema(description = "Fecha de vencimiento de la patente", example = "10/03/2038", type = "string")
        LocalDate fechaVencimiento,
        @Schema(description = "Jurisdicción de la patente", example = "US")
        String jurisdiccion,
        @Schema(description = "Resumen de la patente")
        String resumen,
        @Schema(description = "Reivindicaciones, una por elemento")
        List<String> reivindicaciones,
        @Schema(description = "Motivo del descarte; null si el conflicto no está DESCARTADO")
        String motivoDescarte,
        @Schema(description = "Usuario que descartó el conflicto; null si no está DESCARTADO", example = "jperez")
        String usuarioDescarte,
        @Schema(description = "Fecha y hora del descarte; null si no está DESCARTADO", type = "string")
        LocalDateTime fechaDescarte,
        @Schema(description = "Instantánea de la fórmula usada al detectar el conflicto; null si no fue conservada")
        FormulaComparacionDTO formulaEvaluada,
        @Schema(description = "Mensaje del resultado", example = "Detalle de la patente obtenido correctamente")
        String mensaje) {

    /** Instantánea histórica de la fórmula asociada a la revisión que detectó el conflicto. */
    public record FormulaComparacionDTO(
            @Schema(description = "Nombre de la fórmula", example = "Aleación Cuchilla Diamante A")
            String nombre,
            @Schema(description = "Aplicación técnica declarada", example = "Cadena de corte")
            String aplicacionTecnica,
            @Schema(description = "Estado que tenía la fórmula al evaluarse", example = "APROBADA")
            String estado,
            @Schema(description = "Componentes guardados en la instantánea de esa revisión")
            List<ComponenteFormulaDTO> componentes) {
    }

    /** Material de la composición en la instantánea histórica. */
    public record ComponenteFormulaDTO(
            @Schema(description = "SKU del material", example = "MP-00003")
            String skuMaterial,
            @Schema(description = "Nombre del material", example = "Acero A")
            String nombreMaterial,
            @Schema(description = "Porcentaje del material si lo proporciona Materiales", example = "60.0")
            BigDecimal porcentaje,
            @Schema(description = "Cantidad del material si la proporciona Materiales", example = "2.125")
            BigDecimal cantidad,
            @Schema(description = "Unidad de medida si la proporciona Materiales", example = "kg")
            String unidadMedida) {
    }
}
