package co.edu.univalle.patentsweep.controller;

import co.edu.univalle.patentsweep.config.OpenApiConfig;
import co.edu.univalle.patentsweep.controller.dto.FrecuenciaBarridoRequestDTO;
import co.edu.univalle.patentsweep.controller.dto.FrecuenciaBarridoResponseDTO;
import co.edu.univalle.patentsweep.service.FrecuenciaBarridoService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** HU-06: cambio de la frecuencia del barrido automático, restringido al rol {@code ADMINISTRADOR}. */
@RestController
@RequestMapping("/api/v1/patentes/configuracion")
@Tag(name = "Configuración de barrido", description = "Frecuencia del barrido y criterios de búsqueda IPC/CPC")
@SecurityRequirement(name = OpenApiConfig.ESQUEMA_SEGURIDAD)
public class FrecuenciaController {

    private final FrecuenciaBarridoService frecuenciaBarridoService;

    public FrecuenciaController(FrecuenciaBarridoService frecuenciaBarridoService) {
        this.frecuenciaBarridoService = frecuenciaBarridoService;
    }

    @PutMapping("/frecuencia")
    @PreAuthorize("hasRole('ADMINISTRADOR')")
    @Operation(
            summary = "Cambiar la frecuencia del barrido automático",
            description = "Guarda la frecuencia del barrido (HORAS 1–720, DIAS 1–30, SEMANAS 1–4). Se usa al "
                    + "programar el siguiente barrido, sin interrumpir uno en curso.")
    @ApiResponse(responseCode = "200", description = "Frecuencia de barrido actualizada correctamente")
    @ApiResponse(responseCode = "400", description = "Frecuencia o unidad de tiempo inválidas")
    @ApiResponse(responseCode = "401", description = "No autenticado")
    @ApiResponse(responseCode = "403", description = "Requiere rol ADMINISTRADOR")
    @ApiResponse(responseCode = "500", description = "No fue posible guardar la configuración de frecuencia")
    public ResponseEntity<FrecuenciaBarridoResponseDTO> actualizarFrecuencia(
            @RequestBody FrecuenciaBarridoRequestDTO solicitud, Authentication authentication) {
        String usuarioSesion = authentication != null ? authentication.getName() : null;
        return ResponseEntity.ok(frecuenciaBarridoService.actualizarFrecuencia(solicitud, usuarioSesion));
    }
}
