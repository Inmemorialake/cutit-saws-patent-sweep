package co.edu.univalle.patentsweep.service;

import co.edu.univalle.patentsweep.integration.MaterialesClient;
import co.edu.univalle.patentsweep.model.Conflicto;
import co.edu.univalle.patentsweep.model.enums.EstadoConflicto;
import co.edu.univalle.patentsweep.repository.ConflictoRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;

/**
 * Listado consolidado de conflictos para el Supervisor de producción (HU-07). Solo lee: filtra por estado y por
 * fórmula (ambos opcionales) y devuelve páginas de 20 ítems, del más reciente al más antiguo.
 */
@Service
public class ListadoConflictosService {

    /** Tamaño fijo de página (PB HU-07, criterio 3.1): el llamador no puede cambiarlo. */
    static final int TAMANO_PAGINA = 20;

    private static final Sort ORDEN = Sort.by(Sort.Direction.DESC, "fechaDeteccion")
            .and(Sort.by(Sort.Direction.DESC, "conflictoId"));

    private final ConflictoRepository conflictoRepository;
    private final MaterialesClient materialesClient;

    public ListadoConflictosService(ConflictoRepository conflictoRepository, MaterialesClient materialesClient) {
        this.conflictoRepository = conflictoRepository;
        this.materialesClient = materialesClient;
    }

    /**
     * @param estado    estado a filtrar, o {@code null} para todos
     * @param formulaId fórmula a filtrar, o {@code null} para todas; si viene, primero se verifica en Materiales
     *                  (404 si no existe, 503 si no responde en 5 s)
     * @param pagina    número de página desde 1; una página mayor al total devuelve una página vacía
     */
    public Page<Conflicto> listar(EstadoConflicto estado, String formulaId, int pagina) {
        // La verificación va antes de la consulta a la base: no se retiene una conexión mientras se espera a Materiales.
        if (formulaId != null) {
            materialesClient.verificarFormula(formulaId);
        }
        Specification<Conflicto> filtro = (raiz, consulta, constructor) -> constructor.conjunction();
        if (estado != null) {
            filtro = filtro.and((raiz, consulta, constructor) -> constructor.equal(raiz.get("estado"), estado));
        }
        if (formulaId != null) {
            filtro = filtro.and((raiz, consulta, constructor) -> constructor.equal(raiz.get("formulaId"), formulaId));
        }
        return conflictoRepository.findAll(filtro, PageRequest.of(pagina - 1, TAMANO_PAGINA, ORDEN));
    }
}
