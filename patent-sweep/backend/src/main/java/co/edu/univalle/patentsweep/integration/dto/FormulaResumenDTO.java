package co.edu.univalle.patentsweep.integration.dto;

import com.fasterxml.jackson.annotation.JsonAlias;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

/**
 * Resumen de una fórmula aprobada, un elemento de {@code formulas[]} en la respuesta de
 * `GET /formulas/aprobadas` de Materiales/Fórmulas (HU-01, HU-11 de Materiales).
 *
 * <p>Materiales identifica la fórmula con {@code formulaId}. No se lee {@code fechaUltimaActualizacion}: el barrido no
 * la usa y Materiales la entrega en ISO 8601, mientras que el mapper global de este servicio espera dd/MM/yyyy.
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record FormulaResumenDTO(
        @JsonAlias("formulaId") String codigo,
        String nombre,
        String aplicacionTecnica,
        String estado) {
}
