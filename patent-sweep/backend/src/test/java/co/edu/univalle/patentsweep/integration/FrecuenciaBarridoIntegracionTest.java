package co.edu.univalle.patentsweep.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.matchesPattern;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import co.edu.univalle.patentsweep.model.enums.Rol;
import co.edu.univalle.patentsweep.service.ConfiguracionService;
import java.time.Duration;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

/** HU-06: cambio de frecuencia contra PostgreSQL real (Testcontainers). */
class FrecuenciaBarridoIntegracionTest extends IntegracionBase {

    private static final String RUTA_FRECUENCIA = "/api/v1/patentes/configuracion/frecuencia";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ConfiguracionService configuracionService;

    /** Las demás pruebas comparten la base: se deja la frecuencia inicial del PB (1 DIAS). */
    @AfterEach
    void restaurarFrecuenciaInicial() throws Exception {
        actualizar("{\"valorFrecuencia\": 1, \"unidadTiempo\": \"DIAS\"}", tokenAdministrador());
    }

    @Test
    @DisplayName("200: guarda la frecuencia, conserva los criterios y el planificador la usa")
    void deberiaGuardarLaFrecuenciaYConservarLosCriterios() throws Exception {
        Map<String, Object> antes = configuracionActiva();

        actualizar("{\"valorFrecuencia\": 12, \"unidadTiempo\": \"HORAS\"}", tokenAdministrador())
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.valorFrecuencia").value(12))
                .andExpect(jsonPath("$.unidadTiempo").value("HORAS"))
                .andExpect(jsonPath("$.fechaActualizacion").value(
                        matchesPattern("\\d{2}/\\d{2}/\\d{4} \\d{2}:\\d{2}:\\d{2}")))
                .andExpect(jsonPath("$.mensaje").value("Frecuencia de barrido actualizada correctamente"));

        Map<String, Object> despues = configuracionActiva();
        assertThat(despues.get("frecuencia_valor")).isEqualTo(12);
        assertThat(despues.get("frecuencia_unidad")).isEqualTo("HORAS");
        assertThat(despues.get("frecuencia_horas")).isEqualTo(12);
        assertThat(despues.get("clasificaciones").toString()).isEqualTo(antes.get("clasificaciones").toString());
        assertThat(despues.get("rango_cantidad")).isEqualTo(antes.get("rango_cantidad"));
        assertThat(despues.get("username")).isEqualTo(USUARIO);
        assertThat(jdbc.queryForObject("SELECT count(*) FROM configuracion WHERE activa", Integer.class))
                .isEqualTo(1);
        assertThat(configuracionService.frecuenciaVigente()).isEqualTo(Duration.ofHours(12));
    }

    @Test
    @DisplayName("400: decimales y valores fuera de rango no cambian la frecuencia")
    void deberiaRechazarValoresInvalidosSinPersistir() throws Exception {
        Long idAntes = jdbc.queryForObject(
                "SELECT configuracion_id FROM configuracion WHERE activa", Long.class);

        actualizar("{\"valorFrecuencia\": 12.5, \"unidadTiempo\": \"HORAS\"}", tokenAdministrador())
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("La frecuencia debe ser un número entero positivo"))
                .andExpect(jsonPath("$.traceId").exists());
        actualizar("{\"valorFrecuencia\": 31, \"unidadTiempo\": \"DIAS\"}", tokenAdministrador())
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail")
                        .value("La frecuencia ingresada no es válida. Debe estar entre 1 hora y 30 días"));
        actualizar("{\"valorFrecuencia\": 2}", tokenAdministrador())
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("La unidad de tiempo es obligatoria"));

        assertThat(jdbc.queryForObject("SELECT configuracion_id FROM configuracion WHERE activa", Long.class))
                .isEqualTo(idAntes);
    }

    @Test
    @DisplayName("401 sin token y 403 con rol SERVICIO")
    void deberiaExigirRolAdministrador() throws Exception {
        String cuerpo = "{\"valorFrecuencia\": 6, \"unidadTiempo\": \"HORAS\"}";
        mockMvc.perform(put(RUTA_FRECUENCIA).contentType(MediaType.APPLICATION_JSON).content(cuerpo))
                .andExpect(status().isUnauthorized());
        actualizar(cuerpo, jwtProvider.generarToken("servicio", Rol.SERVICIO))
                .andExpect(status().isForbidden());
    }

    private Map<String, Object> configuracionActiva() {
        return jdbc.queryForMap("""
                SELECT c.frecuencia_valor, c.frecuencia_unidad, c.frecuencia_horas, c.clasificaciones::text,
                       c.rango_cantidad, u.username
                FROM configuracion c LEFT JOIN usuario u ON u.usuario_id = c.usuario_id
                WHERE c.activa
                """);
    }

    private ResultActions actualizar(String cuerpo, String token) throws Exception {
        return mockMvc.perform(put(RUTA_FRECUENCIA)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content(cuerpo));
    }
}
