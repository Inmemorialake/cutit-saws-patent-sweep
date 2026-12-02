package co.edu.univalle.patentsweep.integration;

import static com.github.tomakehurst.wiremock.client.WireMock.getRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.urlEqualTo;
import static org.hamcrest.Matchers.matchesPattern;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import co.edu.univalle.patentsweep.model.enums.OrigenRevision;
import co.edu.univalle.patentsweep.model.enums.ResultadoRevision;
import co.edu.univalle.patentsweep.model.enums.Rol;
import java.sql.Timestamp;
import java.time.LocalDateTime;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

/** HU-05, criterios 1 a 5: historial paginado con BD real y Materiales simulado. */
@TestPropertySource(properties = "patentsweep.barrido.al-iniciar=false")
class HistorialIntegracionTest extends IntegracionBase {

    private static final String HISTORIAL = "/api/v1/patentes/historial/";

    @Autowired
    private MockMvc mockMvc;

    @Test
    @DisplayName("200: devuelve 20 eventos por página, del más reciente al más antiguo y con su usuario")
    void deberiaPaginarElHistorial() throws Exception {
        materialesResponde("form-001", 200, formulaJson("form-001", "APROBADA"));
        insertarEventos(45, "form-001");

        historial("form-001", 1, tokenAdministrador())
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.formulaId").value("form-001"))
                .andExpect(jsonPath("$.pagina").value(1))
                .andExpect(jsonPath("$.totalPaginas").value(3))
                .andExpect(jsonPath("$.totalEventos").value(45))
                .andExpect(jsonPath("$.eventos.length()").value(20))
                .andExpect(jsonPath("$.eventos[0].tipoOrigen").value("BUSQUEDA_MANUAL"))
                .andExpect(jsonPath("$.eventos[0].resultado").value("CON_CONFLICTO"))
                .andExpect(jsonPath("$.eventos[0].usuarioResponsable").value(USUARIO))
                .andExpect(jsonPath("$.eventos[0].fechaEvento")
                        .value(matchesPattern("\\d{2}/\\d{2}/\\d{4} \\d{2}:\\d{2}:\\d{2}")))
                .andExpect(jsonPath("$.eventos[1].tipoOrigen").value("BARRIDO_AUTOMATICO"))
                .andExpect(jsonPath("$.eventos[1].usuarioResponsable").value("SISTEMA"))
                .andExpect(jsonPath("$.mensaje").value("Historial consultado correctamente"));
    }

    @Test
    @DisplayName("200: la última página trae los eventos restantes")
    void deberiaDevolverLaUltimaPagina() throws Exception {
        materialesResponde("form-001", 200, formulaJson("form-001", "APROBADA"));
        insertarEventos(45, "form-001");

        historial("form-001", 3, tokenAdministrador())
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.pagina").value(3))
                .andExpect(jsonPath("$.totalPaginas").value(3))
                .andExpect(jsonPath("$.eventos.length()").value(5));
    }

    @Test
    @DisplayName("200: una página posterior al total devuelve lista vacía y el mensaje del PB")
    void deberiaDevolverVacioCuandoLaPaginaSuperaElTotal() throws Exception {
        materialesResponde("form-001", 200, formulaJson("form-001", "APROBADA"));
        insertarEventos(45, "form-001");

        historial("form-001", 4, tokenAdministrador())
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.pagina").value(4))
                .andExpect(jsonPath("$.totalPaginas").value(3))
                .andExpect(jsonPath("$.totalEventos").value(45))
                .andExpect(jsonPath("$.eventos").isEmpty())
                .andExpect(jsonPath("$.mensaje")
                        .value("No se encontraron registros de historial para esta fórmula"));
    }

    @Test
    @DisplayName("200: una fórmula existente sin eventos devuelve lista vacía y el mensaje del PB")
    void deberiaDevolverVacioCuandoNoHayEventos() throws Exception {
        materialesResponde("form-001", 200, formulaJson("form-001", "APROBADA"));

        historial("form-001", 1, tokenAdministrador())
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalPaginas").value(0))
                .andExpect(jsonPath("$.totalEventos").value(0))
                .andExpect(jsonPath("$.eventos").isEmpty())
                .andExpect(jsonPath("$.mensaje")
                        .value("No se encontraron registros de historial para esta fórmula"));
    }

    @Test
    @DisplayName("400: formulaId sin el formato form-NNN y sin consultar Materiales")
    void deberiaResponder400ConFormatoInvalido() throws Exception {
        historial("FORM-1", 1, tokenAdministrador())
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("El identificador de la fórmula no es válido"));

        org.assertj.core.api.Assertions.assertThat(WIREMOCK.getAllServeEvents()).isEmpty();
    }

    @Test
    @DisplayName("400: pagina que no es un entero mayor o igual a 1")
    void deberiaResponder400ConPaginaInvalida() throws Exception {
        historial("form-001", 0, tokenAdministrador())
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("El número de página no es válido"));

        mockMvc.perform(get(HISTORIAL + "form-001").param("pagina", "abc")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenAdministrador()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("El número de página no es válido"));
    }

    @Test
    @DisplayName("404: la fórmula no existe en Materiales")
    void deberiaResponder404CuandoLaFormulaNoExiste() throws Exception {
        materialesResponde("form-404", 404, "{\"mensaje\":\"no existe\"}");

        historial("form-404", 1, tokenAdministrador())
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.detail").value("La fórmula consultada no fue encontrada"));
    }

    @Test
    @DisplayName("503: Materiales no responde y no se consulta la base")
    void deberiaResponder503CuandoMaterialesNoResponde() throws Exception {
        materialesResponde("form-001", 503, "{\"detalle\":\"caída simulada\"}");

        historial("form-001", 1, tokenAdministrador())
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.detail").value("No fue posible verificar la fórmula. Intente nuevamente"));

        WIREMOCK.verify(1, getRequestedFor(urlEqualTo("/formulas/form-001")));
    }

    @Test
    @DisplayName("401 sin token y 403 con rol SERVICIO")
    void deberiaExigirTokenYRolAdministrador() throws Exception {
        mockMvc.perform(get(HISTORIAL + "form-001"))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(get(HISTORIAL + "form-001")
                        .header(HttpHeaders.AUTHORIZATION,
                                "Bearer " + jwtProvider.generarToken("servicio", Rol.SERVICIO)))
                .andExpect(status().isForbidden());
    }

    private ResultActions historial(String formulaId, int pagina, String token) throws Exception {
        return mockMvc.perform(get(HISTORIAL + formulaId)
                .param("pagina", String.valueOf(pagina))
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token));
    }

    /**
     * Inserta {@code cantidad} eventos: los más recientes son una búsqueda manual con el usuario de la
     * sesión y un barrido automático; el resto son barridos automáticos con fechas ascendentes.
     */
    private void insertarEventos(int cantidad, String formulaId) {
        Long usuarioId = jdbc.queryForObject("SELECT usuario_id FROM usuario WHERE username = ?",
                Long.class, USUARIO);
        LocalDateTime base = LocalDateTime.of(2026, 10, 1, 10, 0);
        for (int i = 0; i < cantidad - 1; i++) {
            jdbc.update("INSERT INTO revision_formula (formula_id, origen, fecha_revision, resultado) "
                            + "VALUES (?, ?, ?, ?)",
                    formulaId, OrigenRevision.BARRIDO_AUTOMATICO.name(), Timestamp.valueOf(base.plusMinutes(i)),
                    ResultadoRevision.SIN_CONFLICTO.name());
        }
        jdbc.update("INSERT INTO revision_formula (formula_id, usuario_id, origen, fecha_revision, resultado) "
                        + "VALUES (?, ?, ?, ?, ?)",
                formulaId, usuarioId, OrigenRevision.BUSQUEDA_MANUAL.name(),
                Timestamp.valueOf(base.plusMinutes(cantidad - 1)), ResultadoRevision.CON_CONFLICTO.name());
    }
}
