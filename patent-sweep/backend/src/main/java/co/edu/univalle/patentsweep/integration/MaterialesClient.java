package co.edu.univalle.patentsweep.integration;

import co.edu.univalle.patentsweep.exception.FormulaNoEncontradaException;
import co.edu.univalle.patentsweep.exception.IntegracionExternaException;
import co.edu.univalle.patentsweep.exception.ServicioNoDisponibleException;
import co.edu.univalle.patentsweep.integration.dto.DictamenPatenteDTO;
import co.edu.univalle.patentsweep.integration.dto.FormulaExternaDTO;
import co.edu.univalle.patentsweep.integration.dto.FormulaResumenDTO;
import co.edu.univalle.patentsweep.integration.dto.PaginaFormulasAprobadasDTO;
import java.util.ArrayList;
import java.util.List;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.HttpServerErrorException;
import org.springframework.web.client.HttpStatusCodeException;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

/**
 * Cliente de Materiales/Fórmulas. Traduce los errores HTTP a excepciones
 * propias y se protege con Retry (3 intentos, 5 s) y Circuit Breaker.
 */
@Component
public class MaterialesClient {

    private static final int TAMANO_PAGINA = 50;

    private final RestClient restClient;
    private final ResilientExternalCallExecutor llamadas;
    private final String rutaDictamen;

    public MaterialesClient(@Qualifier("materialesRestClient") RestClient restClient,
                            ResilientExternalCallExecutor llamadas,
                            @Value("${patentsweep.materiales.ruta-dictamen}") String rutaDictamen) {
        this.restClient = restClient;
        this.llamadas = llamadas;
        this.rutaDictamen = rutaDictamen;
    }

    /** GET /formulas/{codigo}: detalle de una fórmula con sus componentes. */
    public FormulaExternaDTO obtenerFormula(String formulaId) {
        return llamadas.ejecutarMateriales(() -> obtenerFormulaRemota(formulaId));
    }

    /** Igual que {@link #obtenerFormula} pero con el límite de 5 s y sin reintentos que pide el PB en HU-04. */
    public FormulaExternaDTO verificarFormula(String formulaId) {
        return llamadas.ejecutarVerificacionMateriales(() -> obtenerFormulaRemota(formulaId));
    }

    /**
     * Envía el dictamen a Materiales/Fórmulas. El contador se ejecuta en cada intento HTTP del Retry.
     */
    public void enviarDictamen(String formulaId, DictamenPatenteDTO dictamen, Runnable registrarIntento) {
        llamadas.ejecutarMaterialesDictamen(() -> {
            registrarIntento.run();
            enviarDictamenRemoto(formulaId, dictamen);
            return null;
        });
    }

    private void enviarDictamenRemoto(String formulaId, DictamenPatenteDTO dictamen) {
        try {
            int codigoHttp = restClient.post()
                    .uri(rutaDictamen, formulaId)
                    .body(dictamen)
                    .retrieve()
                    .toBodilessEntity()
                    .getStatusCode()
                    .value();
            if (codigoHttp == 200) {
                return;
            }
            throw new IntegracionExternaException(
                    "Materiales/Fórmulas rechazó el dictamen con HTTP " + codigoHttp);
        } catch (HttpClientErrorException e) {
            throw new IntegracionExternaException(
                    "Materiales/Fórmulas rechazó el dictamen: " + detalleErrorHttp(e), e);
        } catch (HttpServerErrorException e) {
            throw new ServicioNoDisponibleException(
                    "Materiales/Fórmulas no pudo recibir el dictamen: " + detalleErrorHttp(e), e);
        } catch (ResourceAccessException e) {
            throw new ServicioNoDisponibleException("No se pudo comunicar con Materiales/Fórmulas al enviar el dictamen",
                    e);
        } catch (RestClientException e) {
            throw new IntegracionExternaException("No se pudo interpretar la respuesta del dictamen", e);
        }
    }

    private static String detalleErrorHttp(HttpStatusCodeException excepcion) {
        String detalle = excepcion.getResponseBodyAsString().replaceAll("\\s+", " ").strip();
        if (detalle.length() > 500) {
            detalle = detalle.substring(0, 500);
        }
        String traceId = excepcion.getResponseHeaders().getFirst("X-Trace-Id");
        return "HTTP " + excepcion.getStatusCode().value()
                + (traceId == null || traceId.isBlank() ? "" : " (traceId " + traceId + ")")
                + (detalle.isBlank() ? "" : ": " + detalle);
    }

    private FormulaExternaDTO obtenerFormulaRemota(String formulaId) {
        try {
            FormulaExternaDTO formula = restClient.get()
                    .uri("/formulas/{codigo}", formulaId)
                    .retrieve()
                    .body(FormulaExternaDTO.class);
            if (formula == null) {
                throw new ServicioNoDisponibleException("Materiales/Fórmulas respondió sin contenido");
            }
            return formula;
        } catch (HttpClientErrorException.NotFound e) {
            throw new FormulaNoEncontradaException();
        } catch (HttpClientErrorException e) {
            throw new IntegracionExternaException("Materiales/Fórmulas rechazó la consulta", e);
        } catch (HttpServerErrorException | ResourceAccessException e) {
            throw new ServicioNoDisponibleException("No se pudo comunicar con el servicio de Materiales/Fórmulas", e);
        } catch (RestClientException e) {
            throw new IntegracionExternaException("Respuesta ilegible de Materiales/Fórmulas", e);
        }
    }

    /**
     * HU-11: recorre `GET /formulas/aprobadas?pagina={n}&tamanoPagina=50`
     * hasta recibir una lista vacía. El tamaño es fijo en código; el llamador no puede cambiarlo.
     */
    public List<FormulaResumenDTO> listarAprobadas() {
        return llamadas.ejecutarMateriales(this::listarAprobadasRemoto);
    }

    private List<FormulaResumenDTO> listarAprobadasRemoto() {
        List<FormulaResumenDTO> aprobadas = new ArrayList<>();
        int pagina = 1;
        try {
            while (true) {
                int paginaActual = pagina;
                PaginaFormulasAprobadasDTO respuesta = restClient.get()
                        .uri(uri -> uri.path("/formulas/aprobadas")
                                .queryParam("pagina", paginaActual)
                                .queryParam("tamanoPagina", TAMANO_PAGINA)
                                .build())
                        .retrieve()
                        .body(PaginaFormulasAprobadasDTO.class);
                List<FormulaResumenDTO> lote = respuesta == null ? null : respuesta.formulas();
                if (lote == null || lote.isEmpty()) {
                    return aprobadas;
                }
                aprobadas.addAll(lote);
                pagina++;
            }
        } catch (HttpClientErrorException e) {
            throw new IntegracionExternaException("Materiales/Fórmulas rechazó la consulta", e);
        } catch (HttpServerErrorException | ResourceAccessException e) {
            throw new ServicioNoDisponibleException("No se pudo comunicar con el servicio de Materiales/Fórmulas", e);
        } catch (RestClientException e) {
            throw new IntegracionExternaException("Respuesta ilegible de Materiales/Fórmulas", e);
        }
    }
}
