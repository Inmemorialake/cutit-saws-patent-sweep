package co.edu.univalle.patentsweep.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import co.edu.univalle.patentsweep.model.enums.Rol;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.hamcrest.Matchers;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

/** HU-09 de punta a punta: BD real, seguridad JWT y efecto sobre el estado de la fórmula (HU-04). */
class DescarteIntegracionTest extends IntegracionBase {

    private static final String MOTIVO = "La patente protege una aleación con titanio, que la fórmula no usa.";

    @Autowired
    private MockMvc mockMvc;

    private List<Long> conflictos;

    /** Una búsqueda manual de form-001 deja dos conflictos DETECTADOS (PAT-100001 y PAT-100002). */
    @BeforeEach
    void crearConflictos() throws Exception {
        materialesResponde("form-001", 200, formulaJson("form-001", "APROBADA"));
        fuenteResponde(200, patentesMixtas());
        buscar().andExpect(status().isOk());
        conflictos = jdbc.queryForList(
                "SELECT conflicto_id FROM conflicto WHERE formula_id = 'form-001' ORDER BY conflicto_id", Long.class);
        assertThat(conflictos).hasSize(2);
    }

    @Test
    @DisplayName("200: guarda motivo, usuario del token y fecha, y la fórmula pasa a LIBRE sin alertas")
    void deberiaDescartarYLiberarLaFormula() throws Exception {
        descartar(conflictos.get(0), tokenAdministrador())
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.conflictoId").value(String.format("%06d", conflictos.get(0))))
                .andExpect(jsonPath("$.estadoConflicto").value("DESCARTADO"))
                .andExpect(jsonPath("$.usuarioDescarte").value(USUARIO))
                .andExpect(jsonPath("$.fechaDescarte").value(Matchers.matchesPattern(
                        "\\d{2}/\\d{2}/\\d{4} \\d{2}:\\d{2}:\\d{2}")));

        Map<String, Object> fila = jdbc.queryForMap("SELECT c.estado, c.motivo_descarte, c.fecha_descarte, "
                + "u.username FROM conflicto c JOIN usuario u ON u.usuario_id = c.usuario_descarte_id "
                + "WHERE c.conflicto_id = ?", conflictos.get(0));
        assertThat(fila).containsEntry("estado", "DESCARTADO")
                .containsEntry("motivo_descarte", MOTIVO)
                .containsEntry("username", USUARIO);
        assertThat(fila.get("fecha_descarte")).isNotNull();

        // Queda otro conflicto DETECTADO: la fórmula sigue bloqueada, con una sola alerta activa.
        consultarEstado()
                .andExpect(jsonPath("$.estado").value("CONFLICTO_DETECTADO"))
                .andExpect(jsonPath("$.alertasActivas.length()").value(1))
                .andExpect(jsonPath("$.alertasActivas[0].conflictoId")
                        .value(String.format("%06d", conflictos.get(1))));

        descartar(conflictos.get(1), tokenAdministrador()).andExpect(status().isOk());
        consultarEstado()
                .andExpect(jsonPath("$.estado").value("LIBRE"))
                .andExpect(jsonPath("$.alertasActivas").isEmpty());
    }

    @Test
    @DisplayName("409: un segundo descarte no cambia el motivo ni el usuario del primero")
    void deberiaResponder409AlRepetir() throws Exception {
        descartar(conflictos.get(0), tokenAdministrador()).andExpect(status().isOk());

        mockMvc.perform(patch(ruta(conflictos.get(0)))
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenAdministrador())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"motivoDescarte\":\"Otro motivo distinto al primero\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("El conflicto ya fue descartado previamente"));

        assertThat(jdbc.queryForObject("SELECT motivo_descarte FROM conflicto WHERE conflicto_id = ?",
                String.class, conflictos.get(0))).isEqualTo(MOTIVO);
    }

    @Test
    @DisplayName("200 y 409: de dos descartes simultáneos solo se aplica uno")
    void deberiaAplicarSoloUnDescarteSimultaneo() throws Exception {
        Long conflictoId = conflictos.get(0);
        String token = tokenAdministrador();
        CountDownLatch salida = new CountDownLatch(1);
        Callable<Integer> intento = () -> {
            salida.await();
            return descartar(conflictoId, token).andReturn().getResponse().getStatus();
        };

        ExecutorService hilos = Executors.newFixedThreadPool(2);
        try {
            List<Future<Integer>> respuestas = new ArrayList<>();
            respuestas.add(hilos.submit(intento));
            respuestas.add(hilos.submit(intento));
            salida.countDown();
            List<Integer> codigos = new ArrayList<>();
            for (Future<Integer> respuesta : respuestas) {
                codigos.add(respuesta.get());
            }
            assertThat(codigos).containsExactlyInAnyOrder(200, 409);
        } finally {
            hilos.shutdownNow();
        }
    }

    @Test
    @DisplayName("500: si la base falla al guardar, hace rollback y el conflicto sigue DETECTADO")
    void deberiaHacerRollbackAnteFalloDeLaBase() throws Exception {
        jdbc.execute("CREATE OR REPLACE FUNCTION falla_descarte() RETURNS trigger AS $$ "
                + "BEGIN RAISE EXCEPTION 'fallo simulado'; END; $$ LANGUAGE plpgsql");
        jdbc.execute("CREATE TRIGGER tr_falla_descarte BEFORE UPDATE ON conflicto "
                + "FOR EACH ROW EXECUTE FUNCTION falla_descarte()");
        try {
            descartar(conflictos.get(0), tokenAdministrador())
                    .andExpect(status().isInternalServerError())
                    .andExpect(jsonPath("$.detail").value("No fue posible descartar el conflicto. Intente nuevamente"));
        } finally {
            jdbc.execute("DROP TRIGGER tr_falla_descarte ON conflicto");
            jdbc.execute("DROP FUNCTION falla_descarte()");
        }

        Map<String, Object> fila = jdbc.queryForMap("SELECT estado, motivo_descarte, usuario_descarte_id "
                + "FROM conflicto WHERE conflicto_id = ?", conflictos.get(0));
        assertThat(fila).containsEntry("estado", "DETECTADO")
                .containsEntry("motivo_descarte", null)
                .containsEntry("usuario_descarte_id", null);
    }

    @Test
    @DisplayName("el descarte es permanente aunque la fórmula cambie de versión (ADR-009)")
    void deberiaMantenerElDescarteEntreVersiones() throws Exception {
        descartar(conflictos.get(0), tokenAdministrador()).andExpect(status().isOk());

        materialesResponde("form-001", 200,
                formulaJson("form-001", "APROBADA").replace("\"version\":\"1\"", "\"version\":\"2\""));
        buscar().andExpect(status().isOk());

        assertThat(jdbc.queryForObject("SELECT count(*) FROM conflicto WHERE formula_id = 'form-001'",
                Integer.class)).isEqualTo(2);
        assertThat(jdbc.queryForObject("SELECT estado FROM conflicto WHERE conflicto_id = ?",
                String.class, conflictos.get(0))).isEqualTo("DESCARTADO");
    }

    @Test
    @DisplayName("404: el conflicto no existe")
    void deberiaResponder404() throws Exception {
        descartar(999999L, tokenAdministrador())
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.detail").value("El conflicto consultado no fue encontrado"));
    }

    @Test
    @DisplayName("401: sin token no se descarta")
    void deberiaResponder401SinToken() throws Exception {
        mockMvc.perform(patch(ruta(conflictos.get(0))).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"motivoDescarte\":\"" + MOTIVO + "\"}"))
                .andExpect(status().isUnauthorized());
        assertThat(jdbc.queryForObject("SELECT estado FROM conflicto WHERE conflicto_id = ?",
                String.class, conflictos.get(0))).isEqualTo("DETECTADO");
    }

    @Test
    @DisplayName("403: el rol SERVICIO no puede descartar")
    void deberiaResponder403ConRolServicio() throws Exception {
        descartar(conflictos.get(0), jwtProvider.generarToken(USUARIO, Rol.SERVICIO))
                .andExpect(status().isForbidden());
        assertThat(jdbc.queryForObject("SELECT estado FROM conflicto WHERE conflicto_id = ?",
                String.class, conflictos.get(0))).isEqualTo("DETECTADO");
    }

    private ResultActions descartar(Long conflictoId, String token) throws Exception {
        return mockMvc.perform(patch(ruta(conflictoId))
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"motivoDescarte\":\"" + MOTIVO + "\"}"));
    }

    private ResultActions buscar() throws Exception {
        return mockMvc.perform(post(RUTA)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenAdministrador())
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"formulaId\":\"form-001\"}"));
    }

    private ResultActions consultarEstado() throws Exception {
        return mockMvc.perform(get("/api/v1/patentes/estado/form-001")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenAdministrador()))
                .andExpect(status().isOk());
    }

    private static String ruta(Long conflictoId) {
        return "/api/v1/patentes/conflictos/" + String.format("%06d", conflictoId) + "/descarte";
    }
}
