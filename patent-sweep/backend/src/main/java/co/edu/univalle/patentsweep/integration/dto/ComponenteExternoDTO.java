package co.edu.univalle.patentsweep.integration.dto;

import com.fasterxml.jackson.annotation.JsonAlias;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import java.math.BigDecimal;

/** Componente de una fórmula con el contrato de Materiales/Fórmulas y compatibilidad con el formato anterior. */
@JsonIgnoreProperties(ignoreUnknown = true)
public record ComponenteExternoDTO(
        @JsonAlias("sku") String skuMaterial,
        @JsonAlias("nombre") String nombreMaterial,
        BigDecimal porcentaje,
        BigDecimal cantidad,
        String unidadMedida) {

    public ComponenteExternoDTO(String skuMaterial, String nombreMaterial, BigDecimal porcentaje) {
        this(skuMaterial, nombreMaterial, porcentaje, null, null);
    }
}
