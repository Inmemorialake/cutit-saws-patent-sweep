package co.edu.univalle.patentsweep.controller;

import co.edu.univalle.patentsweep.config.OpenApiConfig;
import co.edu.univalle.patentsweep.controller.dto.DescarteRequestDTO;
import co.edu.univalle.patentsweep.controller.dto.DescarteResponseDTO;
import co.edu.univalle.patentsweep.model.Conflicto;
import co.edu.univalle.patentsweep.service.DescarteService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Pattern;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Descarte manual de un conflicto como falso positivo (HU-09). */
@RestController
@RequestMapping("/api/v1/patentes")
@Tag(name = "Gestión de Conflictos", description = "Revisión humana de los conflictos de patentes detectados")
@SecurityRequirement(name = OpenApiConfig.ESQUEMA_SEGURIDAD)
@Validated
public class DescarteController {

    static final String MENSAJE_EXITO = "Conflicto descartado correctamente";
    static final String MENSAJE_ID_INVALIDO = "El identificador del conflicto no es válido";

    private final DescarteService descarteService;

    public DescarteController(DescarteService descarteService) {
        this.descarteService = descarteService;
    }

    @PatchMapping("/conflictos/{conflictoId}/descarte")
    @PreAuthorize("hasRole('ADMINISTRADOR')")
    @Operation(summary = "Descartar un conflicto como falso positivo",
            description = "Pasa el conflicto de DETECTADO a DESCARTADO y guarda el motivo, el usuario del token "
                    + "y la fecha. El descarte es permanente para la pareja fórmula-patente, aunque la fórmula "
                    + "cambie de versión, y deja de contar como alerta activa en el estado de la fórmula.")
    @ApiResponse(responseCode = "200", description = "Conflicto descartado")
    @ApiResponse(responseCode = "400", description = "conflictoId sin 6 dígitos o motivo fuera de 10 a 500 caracteres")
    @ApiResponse(responseCode = "401", description = "Sin token JWT")
    @ApiResponse(responseCode = "403", description = "Sin rol ADMINISTRADOR")
    @ApiResponse(responseCode = "404", description = "El conflicto no existe")
    @ApiResponse(responseCode = "409", description = "El conflicto ya estaba DESCARTADO")
    @ApiResponse(responseCode = "500", description = "Fallo de la base de datos; el conflicto sigue DETECTADO")
    public ResponseEntity<DescarteResponseDTO> descartar(
            @PathVariable @Pattern(regexp = "^\\d{6}$", message = MENSAJE_ID_INVALIDO) String conflictoId,
            @Valid @RequestBody DescarteRequestDTO solicitud) {

        String usuarioSesion = SecurityContextHolder.getContext().getAuthentication().getName();
        Conflicto conflicto = descarteService.descartar(
                Long.valueOf(conflictoId), solicitud.motivoDescarte(), usuarioSesion);
        return ResponseEntity.ok(new DescarteResponseDTO(
                String.format("%06d", conflicto.getConflictoId()),
                conflicto.getEstado(),
                usuarioSesion,
                conflicto.getFechaDescarte(),
                MENSAJE_EXITO));
    }
}
