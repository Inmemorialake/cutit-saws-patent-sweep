package co.edu.univalle.patentsweep.model;

import co.edu.univalle.patentsweep.model.enums.EstadoEvaluacion;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import java.time.LocalDateTime;
import java.util.Map;
import java.util.UUID;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/**
 * Solicitud de evaluación de una fórmula hecha por Materiales/Fórmulas (ER: EvaluacionFormula).
 * HU-03 la escribe; HU-04 la consulta para calcular PENDIENTE_REVISION.
 */
@Entity
@Table(name = "evaluacion_formula")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class EvaluacionFormula {

    @Id
    @Column(name = "evaluacion_id")
    private UUID evaluacionId;

    @Pattern(regexp = "^form-\\d{3}$", message = "El código de la fórmula debe tener el formato form-NNN")
    @Column(name = "formula_id", nullable = false, length = 20)
    private String formulaId;

    /** Ticket de Materiales/Fórmulas; es único en la base y sirve para detectar solicitudes repetidas. */
    @NotBlank(message = "El ticket es obligatorio")
    @Pattern(regexp = "^tck-\\d{3}$", message = "El ticket debe tener el formato tck-NNN")
    @Column(nullable = false, length = 100)
    private String ticket;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private EstadoEvaluacion estado;

    /** SIN_INFRACCION o INFRACCION; nulo mientras no haya resultado. */
    @Column(length = 30)
    private String dictamen;

    /** Foto de la fórmula evaluada (se llena en el procesamiento asíncrono). */
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(columnDefinition = "jsonb")
    private Map<String, Object> componentes;

    @Column(name = "fecha_solicitud", nullable = false)
    private LocalDateTime fechaSolicitud;

    @Column(name = "fecha_finalizacion")
    private LocalDateTime fechaFinalizacion;

    @Builder.Default
    @Column(name = "intentos_callback", nullable = false)
    private int intentosCallback = 0;

    @Column(name = "mensaje_error", columnDefinition = "TEXT")
    private String mensajeError;

}
