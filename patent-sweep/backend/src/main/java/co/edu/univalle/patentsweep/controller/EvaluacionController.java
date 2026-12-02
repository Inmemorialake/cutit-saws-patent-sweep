package co.edu.univalle.patentsweep.controller;

import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import co.edu.univalle.patentsweep.config.OpenApiConfig;
import co.edu.univalle.patentsweep.controller.dto.EvaluacionRequestDTO;
import co.edu.univalle.patentsweep.controller.dto.EvaluacionResponseDTO;
import co.edu.univalle.patentsweep.service.EvaluacionService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import jakarta.validation.Valid;


/** Evaluación automática de una fórmula solicitada por Materiales/Fórmulas (HU-03). */
@RestController 
@RequestMapping("/api/v1/patentes")
@Tag(name = "Evaluación de Fórmulas", description = "Evaluación asíncronica de pantentes para fórmulas nuevas")
@SecurityRequirement(name = OpenApiConfig.ESQUEMA_SEGURIDAD)
public class EvaluacionController {

    static final String MENSAJE_RECIBIDA = "Evaluación recibida y en proceso";

    private final EvaluacionService evaluacionService;

    public EvaluacionController(EvaluacionService evaluacionService) {
        this.evaluacionService = evaluacionService;
    }

    @PostMapping("/evaluar-formula")
    @PreAuthorize("hasAnyRole('SERVICIO','ADMINISTRADOR')")
    @Operation( 
        summary = "Solicitar la evaluación de patentes de una fórmula",
            description = "Registra la solicitud y responde 202 de inmediato. La evaluación se procesa en "
                    + "segundo plano y el dictamen se envía después a Materiales/Fórmulas."
    )
    @ApiResponse(responseCode = "202", description = "Evaluación recibida y en proceso")
    @ApiResponse(responseCode = "400", description = "formulaId o ticketEvaluacionId con formato inválido")
    @ApiResponse(responseCode = "401", description = "Sin token JWT")
    @ApiResponse(responseCode = "403", description = "Sin rol SERVICIO o ADMINISTRADOR")
    @ApiResponse(responseCode = "409", description = "La evaluación para este ticket ya fue recibida")
    @ApiResponse(responseCode = "500", description = "No fue posible recibir la solicitud de evaluación")
    public ResponseEntity<EvaluacionResponseDTO> evaluar (@Valid @RequestBody EvaluacionRequestDTO solicitud) {
        evaluacionService.recibir(solicitud.formulaId(), solicitud.ticketEvaluacionId());
        return ResponseEntity.accepted().body(new EvaluacionResponseDTO(
            solicitud.formulaId(), solicitud.ticketEvaluacionId(), MENSAJE_RECIBIDA));
    }
    
    
}
