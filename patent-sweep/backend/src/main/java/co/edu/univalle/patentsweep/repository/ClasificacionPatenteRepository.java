package co.edu.univalle.patentsweep.repository;

import co.edu.univalle.patentsweep.model.ClasificacionPatente;
import java.util.Collection;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

/** Acceso al catálogo local de clasificaciones IPC/CPC. */
@Repository
public interface ClasificacionPatenteRepository extends JpaRepository<ClasificacionPatente, Long> {

    List<ClasificacionPatente> findByCodigoIn(Collection<String> codigos);
}
