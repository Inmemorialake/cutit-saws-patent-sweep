package co.edu.univalle.patentsweep.integration.dto;

import java.time.LocalDateTime;
import java.util.List;

/** Dictamen de evaluación enviado a Materiales/Fórmulas (PB HU-03, criterio 5). */
public record DictamenPatenteDTO(
        String formulaId,
        String version,
        String ticketEvaluacionId,
        String resultado,
        List<String> patentesEnConflicto,
        int cantidadConflictos,
        LocalDateTime fechaEvaluacion,
        String traceId) {
}
