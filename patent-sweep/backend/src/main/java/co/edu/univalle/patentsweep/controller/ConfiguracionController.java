package co.edu.univalle.patentsweep.controller;

import co.edu.univalle.patentsweep.config.OpenApiConfig;
import co.edu.univalle.patentsweep.controller.dto.CriteriosBusquedaRequestDTO;
import co.edu.univalle.patentsweep.controller.dto.CriteriosBusquedaResponseDTO;
import co.edu.univalle.patentsweep.controller.dto.CriteriosVigentesResponseDTO;
import co.edu.univalle.patentsweep.service.ConfiguracionService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Expone los endpoints de configuración del barrido y parametrización de criterios de búsqueda
 * de patentes (HU-10), restringidos al rol {@code ADMINISTRADOR}.
 */
@RestController
@RequestMapping("/api/v1/patentes/configuracion")
@Tag(name = "Configuración de barrido", description = "Parametrización de criterios de búsqueda IPC/CPC")
@SecurityRequirement(name = OpenApiConfig.ESQUEMA_SEGURIDAD)
public class ConfiguracionController {

    private final ConfiguracionService configuracionService;

    /**
     * Crea el controlador de configuración con su servicio de negocio.
     *
     * @param configuracionService servicio encargado de validar y persistir la configuración
     */
    public ConfiguracionController(ConfiguracionService configuracionService) {
        this.configuracionService = configuracionService;
    }

    /**
     * HU-11: consulta los criterios de búsqueda y la frecuencia vigentes del barrido.
     *
     * @return configuración activa con la fecha desde la que rige
     */
    @GetMapping("/criterios-busqueda")
    @PreAuthorize("hasRole('ADMINISTRADOR')")
    @Operation(
            summary = "Consultar los criterios de búsqueda y la frecuencia vigentes",
            description = "Devuelve las clasificaciones IPC/CPC, el rango de fecha relativo (nulo si no hay "
                    + "límite), la frecuencia del barrido y la fecha de vigencia. Si nunca se modificó, "
                    + "devuelve la configuración inicial."
    )
    @ApiResponse(responseCode = "200", description = "Criterios vigentes obtenidos correctamente")
    @ApiResponse(responseCode = "401", description = "No autenticado")
    @ApiResponse(responseCode = "403", description = "Requiere rol ADMINISTRADOR")
    @ApiResponse(responseCode = "500", description = "Error al leer la configuración")
    public ResponseEntity<CriteriosVigentesResponseDTO> consultarCriteriosBusqueda() {
        return ResponseEntity.ok(configuracionService.consultarCriteriosVigentes());
    }

    /**
     * Actualiza las clasificaciones IPC/CPC y el rango de fecha relativo opcional para futuros
     * barridos, búsquedas y evaluaciones.
     *
     * @param solicitud criterios de búsqueda solicitados por el administrador
     * @param authentication contexto de autenticación JWT de la sesión actual
     * @return respuesta con los criterios vigentes, fecha de vigencia y mensaje de confirmación
     */
    @PutMapping("/criterios-busqueda")
    @PreAuthorize("hasRole('ADMINISTRADOR')")
    @Operation(
            summary = "Actualizar criterios y clasificaciones IPC/CPC de búsqueda",
            description = "Permite al Administrador actualizar las clasificaciones IPC/CPC (1 a 20 únicas) "
                    + "y el rango de fecha relativo opcional para futuros barridos, búsquedas y evaluaciones."
    )
    @ApiResponse(responseCode = "200", description = "Configuración actualizada correctamente")
    @ApiResponse(responseCode = "400", description = "Criterios o rango de fechas inválidos")
    @ApiResponse(responseCode = "401", description = "No autenticado")
    @ApiResponse(responseCode = "403", description = "Requiere rol ADMINISTRADOR")
    @ApiResponse(responseCode = "500", description = "Error interno al persistir la configuración")
    public ResponseEntity<CriteriosBusquedaResponseDTO> actualizarCriteriosBusqueda(
            @RequestBody CriteriosBusquedaRequestDTO solicitud,
            Authentication authentication) {
        String usuarioSesion = authentication != null ? authentication.getName() : null;
        CriteriosBusquedaResponseDTO respuesta =
                configuracionService.actualizarCriteriosBusqueda(solicitud, usuarioSesion);
        return ResponseEntity.ok(respuesta);
    }
}
