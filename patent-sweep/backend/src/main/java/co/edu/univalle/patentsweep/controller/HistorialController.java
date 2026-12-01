package co.edu.univalle.patentsweep.controller;

import co.edu.univalle.patentsweep.config.OpenApiConfig;
import co.edu.univalle.patentsweep.controller.dto.EventoHistorialDTO;
import co.edu.univalle.patentsweep.controller.dto.HistorialResponseDTO;
import co.edu.univalle.patentsweep.controller.mapper.HistorialMapper;
import co.edu.univalle.patentsweep.service.HistorialConsultaService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Pattern;
import java.util.List;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Historial de auditoría de revisiones de patentes de una fórmula (PB HU-05). */
@RestController
@RequestMapping("/api/v1/patentes")
@Tag(name = "Historial de Patentes", description = "Trazabilidad de las revisiones de patentes de una fórmula")
@SecurityRequirement(name = OpenApiConfig.ESQUEMA_SEGURIDAD)
@Validated
public class HistorialController {

    public static final String MENSAJE_EXITO = "Historial consultado correctamente";
    public static final String MENSAJE_SIN_REGISTROS =
            "No se encontraron registros de historial para esta fórmula";

    private final HistorialConsultaService historialService;
    private final HistorialMapper mapper;

    public HistorialController(HistorialConsultaService historialService, HistorialMapper mapper) {
        this.historialService = historialService;
        this.mapper = mapper;
    }

    @GetMapping("/historial/{formulaId}")
    @PreAuthorize("hasRole('ADMINISTRADOR')")
    @Operation(summary = "Consultar el historial de auditoría de una fórmula",
            description = "Devuelve los eventos de revisión de patentes de la fórmula, de 20 en 20 y del más "
                    + "reciente al más antiguo. La fórmula se verifica en Materiales/Fórmulas y el usuario "
                    + "responsable sale del token de la sesión para las búsquedas manuales.")
    @ApiResponse(responseCode = "200", description = "Historial consultado exitosamente (con o sin eventos)")
    @ApiResponse(responseCode = "400", description = "formulaId o pagina con formato inválido")
    @ApiResponse(responseCode = "401", description = "No autenticado")
    @ApiResponse(responseCode = "403", description = "Sin rol ADMINISTRADOR")
    @ApiResponse(responseCode = "404", description = "La fórmula no existe en Materiales/Fórmulas")
    @ApiResponse(responseCode = "503", description = "Materiales/Fórmulas no respondió en 5 s")
    @ApiResponse(responseCode = "500", description = "Error interno al consultar la base de datos")
    public ResponseEntity<HistorialResponseDTO> consultarHistorial(
            @PathVariable
            @Pattern(regexp = "^form-\\d{3}$", message = "El identificador de la fórmula no es válido")
            String formulaId,
            @RequestParam(defaultValue = "1")
            @Min(value = 1, message = "El número de página no es válido")
            int pagina) {

        HistorialConsultaService.PaginaHistorial resultado = historialService.consultar(formulaId, pagina);
        List<EventoHistorialDTO> eventos = resultado.eventos().stream().map(mapper::aEvento).toList();
        return ResponseEntity.ok(new HistorialResponseDTO(
                resultado.formulaId(),
                resultado.pagina(),
                resultado.totalPaginas(),
                resultado.totalEventos(),
                eventos,
                eventos.isEmpty() ? MENSAJE_SIN_REGISTROS : MENSAJE_EXITO
        ));
    }
}
