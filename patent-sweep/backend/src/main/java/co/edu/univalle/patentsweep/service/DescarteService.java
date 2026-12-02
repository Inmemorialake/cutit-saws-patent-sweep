package co.edu.univalle.patentsweep.service;

import co.edu.univalle.patentsweep.exception.ConflictoNoEncontradoException;
import co.edu.univalle.patentsweep.exception.ConflictoYaDescartadoException;
import co.edu.univalle.patentsweep.model.Conflicto;
import co.edu.univalle.patentsweep.model.Usuario;
import co.edu.univalle.patentsweep.model.enums.EstadoConflicto;
import co.edu.univalle.patentsweep.repository.ConflictoRepository;
import co.edu.univalle.patentsweep.repository.UsuarioRepository;
import java.time.Clock;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Descarte manual de un conflicto como falso positivo (PB HU-09). El estado de la fórmula (HU-04) se calcula
 * en cada consulta (ADR-003), así que un conflicto DESCARTADO deja de ser alerta activa sin más pasos.
 */
@Service
public class DescarteService {

    private final ConflictoRepository conflictoRepository;
    private final UsuarioRepository usuarioRepository;
    private final Clock reloj;

    public DescarteService(ConflictoRepository conflictoRepository, UsuarioRepository usuarioRepository,
                           Clock reloj) {
        this.conflictoRepository = conflictoRepository;
        this.usuarioRepository = usuarioRepository;
        this.reloj = reloj;
    }

    /**
     * Pasa el conflicto de DETECTADO a DESCARTADO. El bloqueo de la fila serializa los descartes simultáneos
     * (PB 5.2) y cualquier fallo de la base revierte la transacción, así el conflicto sigue DETECTADO (PB 5.3).
     */
    @Transactional
    public Conflicto descartar(Long conflictoId, String motivo, String username) {
        Conflicto conflicto = conflictoRepository.buscarParaDescartar(conflictoId)
                .orElseThrow(ConflictoNoEncontradoException::new);
        if (conflicto.getEstado() == EstadoConflicto.DESCARTADO) {
            throw new ConflictoYaDescartadoException();
        }
        Usuario usuario = usuarioRepository.findByUsername(username)
                .orElseThrow(() -> new IllegalStateException("El usuario de la sesión no existe: " + username));

        conflicto.setEstado(EstadoConflicto.DESCARTADO);
        conflicto.setMotivoDescarte(motivo);
        conflicto.setUsuarioDescarte(usuario);
        conflicto.setFechaDescarte(LocalDateTime.now(reloj).truncatedTo(ChronoUnit.SECONDS));
        return conflictoRepository.saveAndFlush(conflicto);
    }
}
