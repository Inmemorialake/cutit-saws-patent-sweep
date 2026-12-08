package co.edu.univalle.patentsweep.repository;

import co.edu.univalle.patentsweep.model.Conflicto;
import co.edu.univalle.patentsweep.model.enums.EstadoConflicto;
import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

/** Acceso a datos de conflictos (P04 Repository). */
@Repository
public interface ConflictoRepository extends JpaRepository<Conflicto, Long>,
        JpaSpecificationExecutor<Conflicto> {

    /** Búsqueda por pareja fórmula-patente sin importar versión (ADR-009). */
    Optional<Conflicto> findByFormulaIdAndPatente_PatenteId(String formulaId, Long patenteId);

    Optional<Conflicto> findByFormulaIdAndPatente_PatenteIdAndVersionFormula(String formulaId, Long patenteId,
                                                                              String versionFormula);

    List<Conflicto> findByFormulaIdAndEstadoOrderByFechaDeteccionDesc(
            String formulaId, EstadoConflicto estado);

    long countByFormulaIdAndEstado(String formulaId, EstadoConflicto estado);

    /** Listado paginado de HU-07: trae la patente en la misma consulta para no hacer una por fila. */
    @Override
    @EntityGraph(attributePaths = "patente")
    Page<Conflicto> findAll(Specification<Conflicto> filtro, Pageable paginacion);

    /**
     * Lee el conflicto con bloqueo de escritura (SELECT ... FOR UPDATE) para el descarte de HU-09: si llegan
     * dos descartes a la vez, el segundo espera al primero y ya lo encuentra DESCARTADO (PB 5.2).
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT c FROM Conflicto c WHERE c.conflictoId = :conflictoId")
    Optional<Conflicto> buscarParaDescartar(@Param("conflictoId") Long conflictoId);

    /** Ficha de HU-08: trae la patente, la revisión histórica y el usuario del descarte en la misma consulta. */
    @EntityGraph(attributePaths = {"patente", "revision", "usuarioDescarte"})
    Optional<Conflicto> findFichaByConflictoId(Long conflictoId);
}
