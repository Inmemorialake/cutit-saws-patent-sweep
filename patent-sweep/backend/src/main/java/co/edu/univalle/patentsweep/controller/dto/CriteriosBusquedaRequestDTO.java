package co.edu.univalle.patentsweep.controller.dto;

import java.util.List;

public record CriteriosBusquedaRequestDTO(
        List<String> clasificaciones,
        RangoFechaRelativoDTO rangoFechaRelativo
) {
}
