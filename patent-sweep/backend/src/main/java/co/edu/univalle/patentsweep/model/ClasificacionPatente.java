package co.edu.univalle.patentsweep.model;

import co.edu.univalle.patentsweep.model.enums.TipoClasificacionPatente;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** Catálogo local de clasificaciones IPC/CPC precargadas (tabla clasificacion_patente). */
@Entity
@Table(name = "clasificacion_patente")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ClasificacionPatente {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "clasificacion_id")
    private Long clasificacionId;

    @Column(nullable = false, unique = true, length = 15)
    private String codigo;

    @Column(columnDefinition = "TEXT")
    private String descripcion;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 3)
    private TipoClasificacionPatente tipo;
}
