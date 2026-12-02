package co.edu.univalle.patentsweep.integration;

import static com.github.tomakehurst.wiremock.client.WireMock.equalTo;
import static com.github.tomakehurst.wiremock.client.WireMock.getRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.matching;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathEqualTo;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import co.edu.univalle.patentsweep.model.enums.Rol;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

/** HU-10: pruebas de integración sobre criterios de búsqueda y su interacción con búsqueda manual. */
class ConfiguracionCriteriosIntegracionTest extends IntegracionBase {

    private static final String RUTA_CRITERIOS = "/api/v1/patentes/configuracion/criterios-busqueda";

    @Autowired
    private MockMvc mockMvc;

    @Test
    @DisplayName("200: actualiza clasificaciones y rango en MESES y deja una configuración activa")
    void deberiaActualizarCriteriosConRangoEnMeses() throws Exception {
        String cuerpo = """
                {
                  "clasificaciones": ["B27B 17/00", "B24D 3/00"],
                  "rangoFechaRelativo": {
                    "cantidad": 5,
                    "unidad": "MESES"
                  }
                }
                """;

        actualizarCriterios(cuerpo, tokenAdministrador())
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.clasificaciones.length()").value(2))
                .andExpect(jsonPath("$.clasificaciones[0]").value("B27B 17/00"))
                .andExpect(jsonPath("$.clasificaciones[1]").value("B24D 3/00"))
                .andExpect(jsonPath("$.rangoFechaRelativo.cantidad").value(5))
                .andExpect(jsonPath("$.rangoFechaRelativo.unidad").value("MESES"))
                .andExpect(jsonPath("$.fechaVigencia").isNotEmpty())
                .andExpect(jsonPath("$.mensaje")
                        .value("Configuración de criterios de búsqueda actualizada correctamente"));

        Integer activas = jdbc.queryForObject(
                "SELECT count(*) FROM configuracion WHERE activa = true",
                Integer.class);
        assertThat(activas).isEqualTo(1);
    }

    @Test
    @DisplayName("200: permite guardar criterios sin rango de fecha relativo (null)")
    void deberiaGuardarCriteriosSinRango() throws Exception {
        String cuerpo = """
                {
                  "clasificaciones": ["B27B 17/00"],
                  "rangoFechaRelativo": null
                }
                """;

        actualizarCriterios(cuerpo, tokenAdministrador())
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.clasificaciones.length()").value(1))
                .andExpect(jsonPath("$.clasificaciones[0]").value("B27B 17/00"))
                .andExpect(jsonPath("$.rangoFechaRelativo").doesNotExist());
    }

    @Test
    @DisplayName("400: rechaza clasificaciones vacías, duplicadas o rango con unidad inválida")
    void deberiaRechazarConfiguracionInvalida() throws Exception {
        actualizarCriterios("{\"clasificaciones\":[],\"rangoFechaRelativo\":null}", tokenAdministrador())
                .andExpect(status().isBadRequest());

        actualizarCriterios(
                "{\"clasificaciones\":[\"B27B 17/00\",\"B27B 17/00\"],\"rangoFechaRelativo\":null}",
                tokenAdministrador())
                .andExpect(status().isBadRequest());

        actualizarCriterios(
                "{\"clasificaciones\":[\"B27B 17/00\"],\"rangoFechaRelativo\":{\"cantidad\":5,\"unidad\":\"DIAS\"}}",
                tokenAdministrador())
                .andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("401 sin token y 403 con rol SERVICIO")
    void deberiaExigirAutenticacionYRolAdministrador() throws Exception {
        String cuerpo = "{\"clasificaciones\":[\"B27B 17/00\"],\"rangoFechaRelativo\":null}";

        mockMvc.perform(put(RUTA_CRITERIOS)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(cuerpo))
                .andExpect(status().isUnauthorized());

        actualizarCriterios(cuerpo, jwtProvider.generarToken("servicio", Rol.SERVICIO))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("200: búsqueda manual envía clasificaciones y fechaSolicitudDesde cuando hay rango")
    void deberiaEnviarFechaSolicitudDesdeCuandoHayRango() throws Exception {
        actualizarCriterios(
                """
                {
                  "clasificaciones": ["B24D 3/00"],
                  "rangoFechaRelativo": {
                    "cantidad": 5,
                    "unidad": "MESES"
                  }
                }
                """,
                tokenAdministrador())
                .andExpect(status().isOk());

        materialesResponde("form-002", 200, formulaJson("form-002", "APROBADA"));
        fuenteResponde(200, "[]");

        mockMvc.perform(post(RUTA)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenAdministrador())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"formulaId\":\"form-002\"}"))
                .andExpect(status().isOk());

        WIREMOCK.verify(getRequestedFor(urlPathEqualTo("/patentes/buscar"))
                .withQueryParam("clasificaciones", equalTo("B24D 3/00"))
                .withQueryParam("fechaSolicitudDesde", matching("\\d{4}-\\d{2}-\\d{2}")));
    }

    @Test
    @DisplayName("200: búsqueda manual envía clasificaciones pero NO fechaSolicitudDesde cuando no hay rango")
    void noDeberiaEnviarFechaSolicitudDesdeSinRango() throws Exception {
        actualizarCriterios(
                """
                {
                  "clasificaciones": ["B27B 17/00"],
                  "rangoFechaRelativo": null
                }
                """,
                tokenAdministrador())
                .andExpect(status().isOk());

        materialesResponde("form-001", 200, formulaJson("form-001", "APROBADA"));
        fuenteResponde(200, patentesMixtas());

        mockMvc.perform(post(RUTA)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenAdministrador())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"formulaId\":\"form-001\"}"))
                .andExpect(status().isOk());

        WIREMOCK.verify(getRequestedFor(urlPathEqualTo("/patentes/buscar"))
                .withQueryParam("clasificaciones", equalTo("B27B 17/00"))
                .withoutQueryParam("fechaSolicitudDesde"));
    }

    private ResultActions actualizarCriterios(String jsonBody, String token) throws Exception {
        return mockMvc.perform(put(RUTA_CRITERIOS)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content(jsonBody));
    }
}
