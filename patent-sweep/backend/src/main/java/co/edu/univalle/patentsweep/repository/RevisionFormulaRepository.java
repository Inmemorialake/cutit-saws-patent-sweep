package co.edu.univalle.patentsweep.repository;

import co.edu.univalle.patentsweep.model.RevisionFormula;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.repository.Repository;

/**
 * Historial de revisiones solo de inserción (P18, DA-10): expone guardar y consultar la última;
 * no hay operaciones de actualización ni de borrado.
 */
@org.springframework.stereotype.Repository
public interface RevisionFormulaRepository extends Repository<RevisionFormula, Long> {

    RevisionFormula save(RevisionFormula revision);

    Optional<RevisionFormula> findFirstByFormulaIdOrderByFechaRevisionDescRevisionIdDesc(String formulaId);

    /** Página del historial de una fórmula (HU-05), de la más reciente a la más antigua. */
    @EntityGraph(attributePaths = "usuario")
    Page<RevisionFormula> findByFormulaIdOrderByFechaRevisionDescRevisionIdDesc(String formulaId, Pageable pageable);
}
