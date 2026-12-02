package co.edu.univalle.patentsweep.service;

import co.edu.univalle.patentsweep.exception.ConflictoNoEncontradoException;
import co.edu.univalle.patentsweep.model.Conflicto;
import co.edu.univalle.patentsweep.repository.ConflictoRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Ficha técnica de una patente en conflicto (PB HU-08). Los datos se leen de la base de Patent Sweep, donde se
 * guardaron al registrar el conflicto (PB 3.8): no se consulta la fuente externa.
 */
@Service
public class FichaConflictoService {

    private final ConflictoRepository conflictoRepository;

    public FichaConflictoService(ConflictoRepository conflictoRepository) {
        this.conflictoRepository = conflictoRepository;
    }

    @Transactional(readOnly = true)
    public Conflicto consultar(Long conflictoId) {
        return conflictoRepository.findFichaByConflictoId(conflictoId)
                .orElseThrow(ConflictoNoEncontradoException::new);
    }
}
