package co.edu.univalle.patentsweep.controller.dto;

import com.fasterxml.jackson.annotation.JsonFormat;
import java.time.LocalDateTime;
import java.util.List;

public record CriteriosBusquedaResponseDTO(
        List<String> clasificaciones,
        RangoFechaRelativoDTO rangoFechaRelativo,
        @JsonFormat(pattern = "dd/MM/yyyy HH:mm:ss")
        LocalDateTime fechaVigencia,
        String mensaje
) {
}
