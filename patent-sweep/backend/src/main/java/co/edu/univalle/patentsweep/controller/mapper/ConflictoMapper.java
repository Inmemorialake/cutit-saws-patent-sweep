package co.edu.univalle.patentsweep.controller.mapper;

import co.edu.univalle.patentsweep.controller.dto.AlertaActivaDTO;
import co.edu.univalle.patentsweep.controller.dto.BusquedaResponseDTO;
import co.edu.univalle.patentsweep.controller.dto.ConflictoListadoDTO;
import co.edu.univalle.patentsweep.controller.dto.ConflictoResumenDTO;
import co.edu.univalle.patentsweep.controller.dto.FichaConflictoDTO;
import co.edu.univalle.patentsweep.controller.dto.FichaConflictoDTO.ComponenteFormulaDTO;
import co.edu.univalle.patentsweep.controller.dto.FichaConflictoDTO.FormulaComparacionDTO;
import co.edu.univalle.patentsweep.controller.dto.ListadoConflictosResponseDTO;
import co.edu.univalle.patentsweep.model.Conflicto;
import co.edu.univalle.patentsweep.model.Patente;
import co.edu.univalle.patentsweep.model.RevisionFormula;
import co.edu.univalle.patentsweep.model.enums.EstadoConflicto;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Arrays;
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
    static final String MENSAJE_FICHA = "Detalle de la patente obtenido correctamente";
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

    /** Ficha de HU-08 (PB 3.1 a 3.5): los datos del descarte solo se exponen si el conflicto está DESCARTADO. */
    public FichaConflictoDTO aFicha(Conflicto conflicto) {
        Patente patente = conflicto.getPatente();
        boolean descartado = conflicto.getEstado() == EstadoConflicto.DESCARTADO;
        return new FichaConflictoDTO(
                String.format("%06d", conflicto.getConflictoId()),
                conflicto.getFormulaId(),
                conflicto.getVersionFormula(),
                patente.getCodigoPatente(),
                cortarTitulo(patente.getTitulo()),
                patente.getTipoProducto(),
                patente.getEstadoVigencia(),
                conflicto.getEstado(),
                conflicto.getFechaDeteccion(),
                patente.getFechaSolicitud(),
                patente.getFechaConcesion(),
                patente.getFechaVencimiento(),
                patente.getJurisdiccion(),
                patente.getResumen(),
                separarReivindicaciones(patente.getReivindicaciones()),
                descartado ? conflicto.getMotivoDescarte() : null,
                descartado && conflicto.getUsuarioDescarte() != null
                        ? conflicto.getUsuarioDescarte().getUsername() : null,
                descartado ? conflicto.getFechaDescarte() : null,
                formulaEvaluada(conflicto),
                MENSAJE_FICHA);
    }

    private static FormulaComparacionDTO formulaEvaluada(Conflicto conflicto) {
        RevisionFormula revision = conflicto.getRevision();
        if (revision == null || revision.getParametros() == null) {
            return null;
        }

        Object foto = revision.getParametros().get("formula");
        if (!(foto instanceof Map<?, ?>)) {
            foto = revision.getParametros().get("fotoFormula");
        }
        if (!(foto instanceof Map<?, ?> datosFormula)) {
            return null;
        }

        List<ComponenteFormulaDTO> componentes = new ArrayList<>();
        Object componentesGuardados = datosFormula.get("componentes");
        if (componentesGuardados instanceof List<?> lista) {
            for (Object componente : lista) {
                if (componente instanceof Map<?, ?> datosComponente) {
                    componentes.add(new ComponenteFormulaDTO(
                            texto(datosComponente.get("skuMaterial")),
                            texto(datosComponente.get("nombreMaterial")),
                            decimal(datosComponente.get("porcentaje")),
                            decimal(datosComponente.get("cantidad")),
                            texto(datosComponente.get("unidadMedida"))));
                }
            }
        }

        return new FormulaComparacionDTO(
                texto(datosFormula.get("nombre")),
                texto(datosFormula.get("aplicacionTecnica")),
                texto(datosFormula.get("estado")),
                List.copyOf(componentes));
    }

    private static String texto(Object valor) {
        return valor instanceof String texto ? texto : null;
    }

    private static BigDecimal decimal(Object valor) {
        if (valor instanceof BigDecimal decimal) {
            return decimal;
        }
        return valor instanceof Number numero ? new BigDecimal(numero.toString()) : null;
    }

    /** Las reivindicaciones se guardan unidas por saltos de línea al registrar el conflicto (ConflictoService). */
    private static List<String> separarReivindicaciones(String reivindicaciones) {
        if (reivindicaciones == null || reivindicaciones.isBlank()) {
            return List.of();
        }
        return Arrays.stream(reivindicaciones.split("\\R"))
                .map(String::strip)
                .filter(texto -> !texto.isEmpty())
                .toList();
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
