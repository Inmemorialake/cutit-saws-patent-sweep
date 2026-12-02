package co.edu.univalle.patentsweep.service;

import co.edu.univalle.patentsweep.integration.MaterialesClient;
import co.edu.univalle.patentsweep.model.RevisionFormula;
import co.edu.univalle.patentsweep.repository.RevisionFormulaRepository;
import java.util.List;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Consulta paginada del historial de auditoría de una fórmula (HU-05). Primero verifica en
 * Materiales/Fórmulas que la fórmula exista (404 si no) y que el servicio responda en 5 s (503 si no);
 * después lee los eventos de la base sin modificarlos (P18).
 */
@Service
public class HistorialConsultaService {

    /** PB HU-05: máximo de eventos por página. */
    public static final int TAMANO_PAGINA = 20;

    private final MaterialesClient materialesClient;
    private final RevisionFormulaRepository revisionRepository;

    public HistorialConsultaService(MaterialesClient materialesClient,
                                    RevisionFormulaRepository revisionRepository) {
        this.materialesClient = materialesClient;
        this.revisionRepository = revisionRepository;
    }

    /** Página solicitada y totales del historial; {@code eventos} puede quedar vacía. */
    public record PaginaHistorial(String formulaId, int pagina, int totalPaginas, long totalEventos,
                                  List<RevisionFormula> eventos) {
    }

    @Transactional(readOnly = true)
    public PaginaHistorial consultar(String formulaId, int pagina) {
        materialesClient.verificarFormula(formulaId);
        Page<RevisionFormula> resultado = revisionRepository
                .findByFormulaIdOrderByFechaRevisionDescRevisionIdDesc(formulaId,
                        PageRequest.of(pagina - 1, TAMANO_PAGINA));
        return new PaginaHistorial(formulaId, pagina, resultado.getTotalPages(),
                resultado.getTotalElements(), resultado.getContent());
    }
}
