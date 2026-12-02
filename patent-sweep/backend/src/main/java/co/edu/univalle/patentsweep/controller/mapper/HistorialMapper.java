package co.edu.univalle.patentsweep.controller.mapper;

import co.edu.univalle.patentsweep.controller.dto.EventoHistorialDTO;
import co.edu.univalle.patentsweep.model.RevisionFormula;
import co.edu.univalle.patentsweep.model.Usuario;
import co.edu.univalle.patentsweep.model.enums.OrigenRevision;
import org.springframework.stereotype.Component;

/**
 * Traduce los eventos del historial a DTO (P05). Solo las búsquedas manuales muestran el usuario del
 * token; los orígenes automáticos se presentan como SISTEMA (PB HU-05, criterio 3.5).
 */
@Component
public class HistorialMapper {

    static final String USUARIO_SISTEMA = "SISTEMA";

    public EventoHistorialDTO aEvento(RevisionFormula revision) {
        return new EventoHistorialDTO(
                revision.getFechaRevision(),
                revision.getOrigen(),
                revision.getResultado(),
                usuarioResponsable(revision));
    }

    private static String usuarioResponsable(RevisionFormula revision) {
        if (revision.getOrigen() != OrigenRevision.BUSQUEDA_MANUAL) {
            return USUARIO_SISTEMA;
        }
        Usuario usuario = revision.getUsuario();
        if (usuario == null || usuario.getUsername() == null || usuario.getUsername().isBlank()) {
            return USUARIO_SISTEMA;
        }
        return usuario.getUsername();
    }
}
