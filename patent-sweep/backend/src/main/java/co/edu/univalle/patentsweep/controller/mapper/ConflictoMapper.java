package co.edu.univalle.patentsweep.controller.mapper;

import co.edu.univalle.patentsweep.controller.dto.AlertaActivaDTO;
import co.edu.univalle.patentsweep.controller.dto.BusquedaResponseDTO;
import co.edu.univalle.patentsweep.controller.dto.ConflictoListadoDTO;
import co.edu.univalle.patentsweep.controller.dto.ConflictoResumenDTO;
import co.edu.univalle.patentsweep.controller.dto.ListadoConflictosResponseDTO;
import co.edu.univalle.patentsweep.model.Conflicto;
import java.util.List;
import java.util.Map;
import org.springframework.data.domain.Page;
import org.springframework.stereotype.Component;

/**
 * Traduce entidades a DTO (P05): al cliente solo se exponen los campos necesarios, nunca la entidad.
 * [Archetype Convention Addition] Mapeo manual para no sumar MapStruct, que no está en el DAS.
 */
@Component
public class ConflictoMapper {

    static final int MAXIMO_TITULO = 60;
    static final String MENSAJE_SIN_CONFLICTOS = "No se detectaron conflictos relacionados con su búsqueda";
    static final String MENSAJE_CON_CONFLICTOS = "Búsqueda completada correctamente";
    static final String MENSAJE_LISTADO = "Listado de conflictos obtenido correctamente";
    static final String MENSAJE_LISTADO_VACIO = "No se encontraron conflictos con los filtros aplicados";

    public AlertaActivaDTO aAlerta(Conflicto conflicto) {
        return new AlertaActivaDTO(
                String.format("%06d", conflicto.getConflictoId()),
                cortarTitulo(conflicto.getPatente().getTitulo()),
                conflicto.getFechaDeteccion());
    }

    private static String cortarTitulo(String titulo) {
        return titulo.length() > MAXIMO_TITULO ? titulo.substring(0, MAXIMO_TITULO) : titulo;
    }

    public ConflictoResumenDTO aResumen(Conflicto conflicto) {
        return new ConflictoResumenDTO(
                String.format("%06d", conflicto.getConflictoId()),
                cortarTitulo(conflicto.getPatente().getTitulo()),
                conflicto.getPatente().getTipoProducto(),
                conflicto.getPatente().getEstadoVigencia(),
                conflicto.getPatente().getFechaConcesion());
    }

    public BusquedaResponseDTO aRespuestaDeBusqueda(String formulaId, List<Conflicto> conflictos) {
        List<ConflictoResumenDTO> filas = conflictos.stream().map(this::aResumen).toList();
        return new BusquedaResponseDTO(formulaId, filas,
                filas.isEmpty() ? MENSAJE_SIN_CONFLICTOS : MENSAJE_CON_CONFLICTOS);
    }

    /** Fila del listado consolidado (HU-07): incluye la fórmula y el código de la patente. */
    public ConflictoListadoDTO aFilaDeListado(Conflicto conflicto, Map<String, String> ultimasVersiones) {
        String version = conflicto.getVersionFormula();
        return new ConflictoListadoDTO(
                String.format("%06d", conflicto.getConflictoId()),
                conflicto.getFormulaId(),
                version,
                version != null && version.equals(ultimasVersiones.get(conflicto.getFormulaId())),
                conflicto.getPatente().getCodigoPatente(),
                cortarTitulo(conflicto.getPatente().getTitulo()),
                conflicto.getEstado(),
                conflicto.getFechaDeteccion());
    }

    /** Una página vacía (filtros sin resultados o página fuera de rango) lleva el mensaje del PB, no un error. */
    public ListadoConflictosResponseDTO aRespuestaDeListado(Page<Conflicto> resultado, int pagina,
                                                            Map<String, String> ultimasVersiones) {
        List<ConflictoListadoDTO> filas = resultado.getContent().stream()
                .map(conflicto -> aFilaDeListado(conflicto, ultimasVersiones))
                .toList();
        return new ListadoConflictosResponseDTO(pagina, resultado.getTotalPages(), resultado.getTotalElements(),
                filas, filas.isEmpty() ? MENSAJE_LISTADO_VACIO : MENSAJE_LISTADO);
    }
}
