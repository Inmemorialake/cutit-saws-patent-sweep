package co.edu.univalle.patentsweep.service;

import co.edu.univalle.patentsweep.integration.MaterialesClient;
import co.edu.univalle.patentsweep.model.Conflicto;
import co.edu.univalle.patentsweep.model.RevisionFormula;
import co.edu.univalle.patentsweep.model.enums.EstadoConflicto;
import co.edu.univalle.patentsweep.repository.ConflictoRepository;
import co.edu.univalle.patentsweep.repository.RevisionFormulaRepository;
import jakarta.persistence.criteria.Order;
import jakarta.persistence.criteria.Path;
import java.util.Collection;
import java.util.HashMap;
import java.util.Map;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;

/**
 * Listado consolidado de conflictos para el Supervisor de producción (HU-07). Solo lee: filtra por estado y por
 * fórmula (ambos opcionales) y devuelve páginas de 20 ítems, por defecto del más reciente al más antiguo.
 */
@Service
public class ListadoConflictosService {

    /** Tamaño fijo de página (PB HU-07, criterio 3.1): el llamador no puede cambiarlo. */
    static final int TAMANO_PAGINA = 20;

    /** Columnas por las que se puede ordenar el listado. */
    public enum CampoOrden { FECHA_DETECCION, CONFLICTO_ID, VERSION }

    /** Orden pedido; sin indicarlo, el del PB: fecha de detección descendente. */
    public record Orden(CampoOrden campo, boolean ascendente) {
        public static final Orden PREDETERMINADO = new Orden(CampoOrden.FECHA_DETECCION, false);
    }

    private final ConflictoRepository conflictoRepository;
    private final MaterialesClient materialesClient;
    private final RevisionFormulaRepository revisionRepository;

    public ListadoConflictosService(ConflictoRepository conflictoRepository, MaterialesClient materialesClient,
                                    RevisionFormulaRepository revisionRepository) {
        this.conflictoRepository = conflictoRepository;
        this.materialesClient = materialesClient;
        this.revisionRepository = revisionRepository;
    }

    /**
     * @param estado    estado a filtrar, o {@code null} para todos
     * @param formulaId fórmula a filtrar, o {@code null} para todas; si viene, primero se verifica en Materiales
     *                  (404 si no existe, 503 si no responde en 5 s)
     * @param pagina    número de página desde 1; una página mayor al total devuelve una página vacía
     * @param orden     columna y sentido del orden
     */
    public Page<Conflicto> listar(EstadoConflicto estado, String formulaId, int pagina, Orden orden) {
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
        if (orden.campo() == CampoOrden.VERSION) {
            filtro = filtro.and(ordenadoPorVersion(orden.ascendente()));
        }
        return conflictoRepository.findAll(filtro, PageRequest.of(pagina - 1, TAMANO_PAGINA, ordenar(orden)));
    }

    /**
     * Versión de cada fórmula según su revisión más reciente (cualquier origen). No consulta a Materiales: si la
     * fórmula cambió y aún no se ha revisado, sigue figurando la anterior.
     */
    public Map<String, String> ultimasVersiones(Collection<Conflicto> conflictos) {
        Map<String, String> versiones = new HashMap<>();
        conflictos.stream().map(Conflicto::getFormulaId).distinct().forEach(formulaId -> revisionRepository
                .findFirstByFormulaIdOrderByFechaRevisionDescRevisionIdDesc(formulaId)
                .map(RevisionFormula::getVersionFormula)
                .ifPresent(version -> versiones.put(formulaId, version)));
        return versiones;
    }

    private static Sort ordenar(Orden orden) {
        Sort.Direction sentido = orden.ascendente() ? Sort.Direction.ASC : Sort.Direction.DESC;
        return switch (orden.campo()) {
            case FECHA_DETECCION -> Sort.by(sentido, "fechaDeteccion").and(Sort.by(sentido, "conflictoId"));
            case CONFLICTO_ID -> Sort.by(sentido, "conflictoId");
            // El orden por versión lo pone la especificación: necesita comparar primero la longitud.
            case VERSION -> Sort.unsorted();
        };
    }

    /** La versión es texto: se ordena por longitud y luego por valor, para que "10" vaya después de "2". */
    private static Specification<Conflicto> ordenadoPorVersion(boolean ascendente) {
        return (raiz, consulta, constructor) -> {
            // La consulta que cuenta el total no admite ORDER BY.
            if (consulta.getResultType() != Long.class && consulta.getResultType() != long.class) {
                Path<String> version = raiz.get("versionFormula");
                Order longitud = ascendente
                        ? constructor.asc(constructor.length(version)) : constructor.desc(constructor.length(version));
                Order valor = ascendente ? constructor.asc(version) : constructor.desc(version);
                consulta.orderBy(longitud, valor, constructor.desc(raiz.get("conflictoId")));
            }
            return constructor.conjunction();
        };
    }
}
