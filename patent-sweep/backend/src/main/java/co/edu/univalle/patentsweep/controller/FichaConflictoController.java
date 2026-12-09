package co.edu.univalle.patentsweep.controller;

import co.edu.univalle.patentsweep.config.OpenApiConfig;
import co.edu.univalle.patentsweep.controller.dto.FichaConflictoDTO;
import co.edu.univalle.patentsweep.controller.mapper.ConflictoMapper;
import co.edu.univalle.patentsweep.service.FichaConflictoService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.constraints.Pattern;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Ficha técnica de la patente en conflicto (HU-08), para cualquier usuario autenticado. */
@RestController
@RequestMapping("/api/v1/patentes")
@Tag(name = "Gestión de Conflictos", description = "Revisión humana de los conflictos de patentes detectados")
@SecurityRequirement(name = OpenApiConfig.ESQUEMA_SEGURIDAD)
@Validated
public class FichaConflictoController {

    static final String MENSAJE_ID_INVALIDO = "El identificador del conflicto no es válido";

    private final FichaConflictoService fichaService;
    private final ConflictoMapper mapper;

    public FichaConflictoController(FichaConflictoService fichaService, ConflictoMapper mapper) {
        this.fichaService = fichaService;
        this.mapper = mapper;
    }

    @GetMapping("/conflictos/{conflictoId}")
    @PreAuthorize("hasRole('ADMINISTRADOR')")
    @Operation(summary = "Consultar la ficha técnica de una patente en conflicto",
            description = "Devuelve los datos de la patente y del conflicto guardados en Patent Sweep (no consulta "
                    + "la fuente externa). Los datos del descarte solo vienen si el conflicto está DESCARTADO.")
    @ApiResponse(responseCode = "200", description = "Ficha obtenida")
    @ApiResponse(responseCode = "400", description = "conflictoId sin 6 dígitos")
    @ApiResponse(responseCode = "401", description = "Sin token JWT")
    @ApiResponse(responseCode = "403", description = "Sin rol ADMINISTRADOR")
    @ApiResponse(responseCode = "404", description = "El conflicto no existe")
    @ApiResponse(responseCode = "500", description = "Fallo al consultar la base de datos")
    public ResponseEntity<FichaConflictoDTO> consultar(
            @PathVariable @Pattern(regexp = "^\\d{6}$", message = MENSAJE_ID_INVALIDO) String conflictoId) {
        return ResponseEntity.ok(mapper.aFicha(fichaService.consultar(Long.valueOf(conflictoId))));
    }
}
