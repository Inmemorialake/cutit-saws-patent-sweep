package co.edu.univalle.patentsweep.integration.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import java.util.List;

/**
 * Una página de `GET /formulas/aprobadas` de Materiales/Fórmulas: los datos de paginación y las fórmulas de esa
 * página en {@code formulas}. Una página más allá de la última llega con {@code formulas} vacío.
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record PaginaFormulasAprobadasDTO(
        Integer pagina,
        Integer tamanoPagina,
        Integer totalRegistros,
        Integer totalPaginas,
        List<FormulaResumenDTO> formulas) {
}
