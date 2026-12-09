package co.edu.univalle.patentsweep.repository;

import co.edu.univalle.patentsweep.model.Configuracion;
import java.util.Optional;
import org.springframework.data.repository.Repository;

/**
 * Historial de configuraciones del barrido (P04 Repository, DA-10): cada cambio guarda una configuración nueva y
 * desactiva la anterior; no hay operaciones de borrado.
 */
@org.springframework.stereotype.Repository
public interface ConfiguracionRepository extends Repository<Configuracion, Long> {

    /** Devuelve la única configuración activa (garantizada por un índice único parcial). */
    Optional<Configuracion> findByActivaTrue();

    Configuracion saveAndFlush(Configuracion configuracion);
}
