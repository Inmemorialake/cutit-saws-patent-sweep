package co.edu.univalle.patentsweep.controller;

import co.edu.univalle.patentsweep.config.OpenApiConfig;
import co.edu.univalle.patentsweep.controller.dto.ListadoConflictosResponseDTO;
import co.edu.univalle.patentsweep.controller.mapper.ConflictoMapper;
import co.edu.univalle.patentsweep.model.enums.EstadoConflicto;
import co.edu.univalle.patentsweep.service.ListadoConflictosService;
import co.edu.univalle.patentsweep.service.ListadoConflictosService.CampoOrden;
import co.edu.univalle.patentsweep.service.ListadoConflictosService.Orden;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.constraints.Pattern;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Listado consolidado de conflictos de patentes para el Supervisor de producción (PB HU-07). */
@RestController
@RequestMapping("/api/v1/patentes")
@Tag(name = "Gestión de conflictos", description = "Listado y filtrado de los conflictos de patentes detectados")
@SecurityRequirement(name = OpenApiConfig.ESQUEMA_SEGURIDAD)
@Validated
public class ConflictoController {

    static final String MENSAJE_ESTADO = "El estado de conflicto indicado no es válido";
    static final String MENSAJE_FORMULA = "El identificador de la fórmula no es válido";
    static final String MENSAJE_PAGINA = "El número de página no es válido";
    static final String MENSAJE_ORDEN = "El criterio de orden no es válido";
    static final String MENSAJE_DIRECCION = "La dirección de orden no es válida";

    private final ListadoConflictosService listadoConflictosService;
    private final ConflictoMapper mapper;

    public ConflictoController(ListadoConflictosService listadoConflictosService, ConflictoMapper mapper) {
        this.listadoConflictosService = listadoConflictosService;
        this.mapper = mapper;
    }

    /** GET /api/v1/patentes/conflictos: lista paginada (20 por página), con filtros y orden opcionales. */
    @GetMapping("/conflictos")
    @PreAuthorize("hasRole('ADMINISTRADOR')")
    @Operation(summary = "Listar los conflictos de patentes detectados",
            description = "Devuelve el listado consolidado de conflictos, del más reciente al más antiguo, en páginas "
                    + "de 20 ítems. Los filtros son opcionales; si se filtra por fórmula, se verifica en Materiales. "
                    + "Una página mayor al total responde 200 con la lista vacía (HU-07).")
    @ApiResponse(responseCode = "200", description = "Listado obtenido (puede venir vacío)")
    @ApiResponse(responseCode = "400", description = "Estado, fórmula o página con formato inválido")
    @ApiResponse(responseCode = "401", description = "No autenticado")
    @ApiResponse(responseCode = "403", description = "Sin rol ADMINISTRADOR")
    @ApiResponse(responseCode = "404", description = "La fórmula filtrada no existe en Materiales")
    @ApiResponse(responseCode = "503", description = "Materiales no respondió en 5 s")
    @ApiResponse(responseCode = "500", description = "Fallo al consultar la base de datos")
    public ResponseEntity<ListadoConflictosResponseDTO> listar(
            @Parameter(description = "Estado del conflicto: DETECTADO o DESCARTADO", example = "DETECTADO")
            @RequestParam(required = false)
            @Pattern(regexp = "^(DETECTADO|DESCARTADO)?$", message = MENSAJE_ESTADO)
            String estadoConflicto,
            @Parameter(description = "Código de la fórmula (form-NNN)", example = "form-001")
            @RequestParam(required = false)
            @Pattern(regexp = "^(form-\\d{3})?$", message = MENSAJE_FORMULA)
            String formulaId,
            @Parameter(description = "Número de página, entero desde 1 (por defecto 1)", example = "1")
            @RequestParam(defaultValue = "1")
            @Pattern(regexp = "^[1-9]\\d{0,6}$", message = MENSAJE_PAGINA)
            String pagina,
            @Parameter(description = "Columna de orden: fechaDeteccion (por defecto), conflictoId o version")
            @RequestParam(required = false)
            @Pattern(regexp = "^(fechaDeteccion|conflictoId|version)?$", message = MENSAJE_ORDEN)
            String ordenarPor,
            @Parameter(description = "Sentido del orden: desc (por defecto) o asc")
            @RequestParam(required = false)
            @Pattern(regexp = "^(asc|desc)?$", message = MENSAJE_DIRECCION)
            String direccion) {
        // Los parámetros llegan como texto para devolver siempre los mensajes del PB, incluso con "abc" o "0".
        EstadoConflicto estado = vacioANulo(estadoConflicto) == null ? null : EstadoConflicto.valueOf(estadoConflicto);
        int numeroPagina = Integer.parseInt(pagina);
        var orden = new Orden(campoDeOrden(ordenarPor), "asc".equals(direccion));
        var resultado = listadoConflictosService.listar(estado, vacioANulo(formulaId), numeroPagina, orden);
        var ultimasVersiones = listadoConflictosService.ultimasVersiones(resultado.getContent());
        return ResponseEntity.ok(mapper.aRespuestaDeListado(resultado, numeroPagina, ultimasVersiones));
    }

    private static CampoOrden campoDeOrden(String ordenarPor) {
        if ("conflictoId".equals(ordenarPor)) {
            return CampoOrden.CONFLICTO_ID;
        }
        return "version".equals(ordenarPor) ? CampoOrden.VERSION : CampoOrden.FECHA_DETECCION;
    }

    /** Un filtro enviado vacío (por ejemplo, {@code ?formulaId=}) equivale a no enviarlo. */
    private static String vacioANulo(String valor) {
        return valor == null || valor.isBlank() ? null : valor;
    }
}
