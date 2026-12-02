package co.edu.univalle.patentsweep.integration;

import static org.hamcrest.Matchers.matchesPattern;
import static org.hamcrest.Matchers.startsWith;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

/**
 * HU-07: el listado y sus filtros contra PostgreSQL real. Los conflictos se generan con la búsqueda manual
 * (HU-02) de dos fórmulas distintas, y uno se descarta directamente en la base de datos.
 */
class ListadoConflictosIntegracionTest extends IntegracionBase {

    private static final String RUTA_LISTADO = "/api/v1/patentes/conflictos";

    @Autowired
    private MockMvc mockMvc;

    @BeforeEach
    void crearConflictos() throws Exception {
        for (String formula : new String[] {"form-001", "form-002"}) {
            materialesResponde(formula, 200, formulaJson(formula, "APROBADA"));
            fuenteResponde(200, patentesMixtas());
            buscar(formula).andExpect(status().isOk());
        }
        // form-001 / PAT-100001 queda descartado (la restricción exige motivo y fecha de descarte).
        jdbc.update("UPDATE conflicto SET estado = 'DESCARTADO', motivo_descarte = 'Falso positivo', "
                + "fecha_descarte = now() WHERE formula_id = 'form-001' AND patente_id = "
                + "(SELECT patente_id FROM patente WHERE codigo_patente = 'PAT-100001')");
    }

    @Test
    @DisplayName("200: sin filtros lista los 4 conflictos, el más reciente primero, con fórmula y código de patente")
    void deberiaListarTodosLosConflictos() throws Exception {
        listar("").andExpect(status().isOk())
                .andExpect(jsonPath("$.pagina").value(1))
                .andExpect(jsonPath("$.totalPaginas").value(1))
                .andExpect(jsonPath("$.totalConflictos").value(4))
                .andExpect(jsonPath("$.conflictos.length()").value(4))
                .andExpect(jsonPath("$.conflictos[0].formulaId").value("form-002"))
                .andExpect(jsonPath("$.conflictos[3].formulaId").value("form-001"))
                .andExpect(jsonPath("$.conflictos[0].versionFormula").value("1"))
                .andExpect(jsonPath("$.conflictos[0].patenteId").value(startsWith("PAT-")))
                .andExpect(jsonPath("$.conflictos[0].fechaDeteccion")
                        .value(matchesPattern("\\d{2}/\\d{2}/\\d{4} \\d{2}:\\d{2}:\\d{2}")))
                .andExpect(jsonPath("$.mensaje").value("Listado de conflictos obtenido correctamente"));
    }

    @Test
    @DisplayName("200: estadoConflicto=DESCARTADO devuelve solo el conflicto descartado")
    void deberiaFiltrarPorEstado() throws Exception {
        listar("?estadoConflicto=DESCARTADO").andExpect(status().isOk())
                .andExpect(jsonPath("$.totalConflictos").value(1))
                .andExpect(jsonPath("$.conflictos[0].patenteId").value("PAT-100001"))
                .andExpect(jsonPath("$.conflictos[0].estadoConflicto").value("DESCARTADO"));

        listar("?estadoConflicto=DETECTADO").andExpect(status().isOk())
                .andExpect(jsonPath("$.totalConflictos").value(3));
    }

    @Test
    @DisplayName("200: formulaId verifica la fórmula en Materiales y devuelve solo sus conflictos")
    void deberiaFiltrarPorFormula() throws Exception {
        listar("?formulaId=form-002").andExpect(status().isOk())
                .andExpect(jsonPath("$.totalConflictos").value(2))
                .andExpect(jsonPath("$.conflictos[0].formulaId").value("form-002"))
                .andExpect(jsonPath("$.conflictos[1].formulaId").value("form-002"));
    }

    @Test
    @DisplayName("200: estado y fórmula se combinan")
    void deberiaCombinarLosFiltros() throws Exception {
        listar("?estadoConflicto=DETECTADO&formulaId=form-001").andExpect(status().isOk())
                .andExpect(jsonPath("$.totalConflictos").value(1))
                .andExpect(jsonPath("$.conflictos[0].patenteId").value("PAT-100002"));
    }

    @Test
    @DisplayName("200: una fórmula sin conflictos devuelve la lista vacía y el mensaje del PB")
    void deberiaResponderVacioParaUnaFormulaSinConflictos() throws Exception {
        materialesResponde("form-003", 200, formulaJson("form-003", "APROBADA"));

        listar("?formulaId=form-003").andExpect(status().isOk())
                .andExpect(jsonPath("$.conflictos").isEmpty())
                .andExpect(jsonPath("$.totalConflictos").value(0))
                .andExpect(jsonPath("$.mensaje").value("No se encontraron conflictos con los filtros aplicados"));
    }

    @Test
    @DisplayName("200: una página mayor al total devuelve la lista vacía y conserva los totales")
    void deberiaResponderVacioConUnaPaginaFueraDeRango() throws Exception {
        listar("?pagina=2").andExpect(status().isOk())
                .andExpect(jsonPath("$.pagina").value(2))
                .andExpect(jsonPath("$.totalPaginas").value(1))
                .andExpect(jsonPath("$.totalConflictos").value(4))
                .andExpect(jsonPath("$.conflictos").isEmpty())
                .andExpect(jsonPath("$.mensaje").value("No se encontraron conflictos con los filtros aplicados"));
    }

    @Test
    @DisplayName("404: la fórmula filtrada no existe en Materiales")
    void deberiaResponder404ConUnaFormulaInexistente() throws Exception {
        materialesResponde("form-404", 404, "{}");

        listar("?formulaId=form-404").andExpect(status().isNotFound())
                .andExpect(jsonPath("$.detail").value("La fórmula consultada no fue encontrada"));
    }

    @Test
    @DisplayName("401: sin token no se puede consultar el listado")
    void deberiaResponder401SinToken() throws Exception {
        mockMvc.perform(get(RUTA_LISTADO)).andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("200: ordena por conflictoId ascendente y por versión, con la última revisada marcada")
    void deberiaOrdenarPorColumna() throws Exception {
        jdbc.update("UPDATE conflicto SET version_formula = '10' WHERE formula_id = 'form-001' AND patente_id = "
                + "(SELECT patente_id FROM patente WHERE codigo_patente = 'PAT-100002')");

        listar("?ordenarPor=conflictoId&direccion=asc").andExpect(status().isOk())
                .andExpect(jsonPath("$.conflictos[0].formulaId").value("form-001"));
        listar("?ordenarPor=version&direccion=desc").andExpect(status().isOk())
                .andExpect(jsonPath("$.totalConflictos").value(4))
                .andExpect(jsonPath("$.conflictos[0].versionFormula").value("10"))
                .andExpect(jsonPath("$.conflictos[0].esUltimaVersion").value(false))
                .andExpect(jsonPath("$.conflictos[1].versionFormula").value("1"))
                .andExpect(jsonPath("$.conflictos[1].esUltimaVersion").value(true));
        listar("?ordenarPor=version&direccion=asc").andExpect(status().isOk())
                .andExpect(jsonPath("$.conflictos[3].versionFormula").value("10"));
    }

    private ResultActions listar(String consulta) throws Exception {
        return mockMvc.perform(get(RUTA_LISTADO + consulta)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenAdministrador()));
    }

    private ResultActions buscar(String formulaId) throws Exception {
        return mockMvc.perform(post(RUTA)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenAdministrador())
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"formulaId\":\"" + formulaId + "\"}"));
    }
}
