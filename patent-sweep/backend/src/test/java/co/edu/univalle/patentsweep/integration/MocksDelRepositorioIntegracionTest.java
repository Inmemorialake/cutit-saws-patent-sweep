package co.edu.univalle.patentsweep.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static com.github.tomakehurst.wiremock.client.WireMock.equalTo;
import static com.github.tomakehurst.wiremock.client.WireMock.matching;
import static com.github.tomakehurst.wiremock.client.WireMock.matchingJsonPath;
import static com.github.tomakehurst.wiremock.client.WireMock.postRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathEqualTo;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import co.edu.univalle.patentsweep.config.JwtProvider;
import co.edu.univalle.patentsweep.model.Barrido;
import co.edu.univalle.patentsweep.model.enums.EstadoBarrido;
import co.edu.univalle.patentsweep.model.enums.EstadoEvaluacion;
import co.edu.univalle.patentsweep.model.enums.EstadoFormula;
import co.edu.univalle.patentsweep.model.enums.Rol;
import co.edu.univalle.patentsweep.service.BarridoService;
import co.edu.univalle.patentsweep.service.EstadoFormulaService;
import com.github.tomakehurst.wiremock.WireMockServer;
import com.github.tomakehurst.wiremock.core.WireMockConfiguration;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.containers.PostgreSQLContainer;

/**
 * Comprueba que los mocks de {@code patent-sweep/mocks/mappings} (los mismos que usan Docker Compose y
 * producción) permiten recorrer HU-01, HU-02, HU-03 y HU-04 de punta a punta. Si alguien rompe o borra un mock, el
 * CI falla aquí en lugar de descubrirlo en la demo.
 */
@SpringBootTest
@AutoConfigureMockMvc
class MocksDelRepositorioIntegracionTest {

    private static final Path MOCKS = Path.of(System.getProperty("user.dir"), "..", "mocks").normalize();
    private static final String USUARIO = "demo";

    static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:16-alpine");
    static final WireMockServer WIREMOCK = new WireMockServer(WireMockConfiguration.options()
            .dynamicPort()
            .usingFilesUnderDirectory(MOCKS.toString()));

    static {
        POSTGRES.start();
        WIREMOCK.start();
    }

    @Autowired
    private BarridoService barridoService;
    @Autowired
    private EstadoFormulaService estadoFormulaService;
    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private JwtProvider jwtProvider;
    @Autowired
    private JdbcTemplate jdbc;

    @DynamicPropertySource
    static void propiedades(DynamicPropertyRegistry registro) {
        registro.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registro.add("spring.datasource.username", POSTGRES::getUsername);
        registro.add("spring.datasource.password", POSTGRES::getPassword);
        registro.add("spring.flyway.enabled", () -> "true");
        registro.add("patentsweep.materiales.url-base", WIREMOCK::baseUrl);
        registro.add("patentsweep.fuente-patentes.url-base", WIREMOCK::baseUrl);
    }

    @BeforeEach
    void limpiar() {
        assertThat(Files.isDirectory(MOCKS.resolve("mappings"))).as("carpeta de mocks %s", MOCKS).isTrue();
        jdbc.update("DELETE FROM conflicto");
        jdbc.update("DELETE FROM revision_formula");
        jdbc.update("DELETE FROM evaluacion_formula");
        jdbc.update("DELETE FROM barrido");
        jdbc.update("INSERT INTO usuario (username, password_hash, rol) VALUES (?, 'hash-de-prueba', 'ADMINISTRADOR') "
                + "ON CONFLICT (username) DO NOTHING", USUARIO);
    }

    @Test
    @DisplayName("HU-01 + HU-04: el barrido con los mocks termina COMPLETADO y deja form-001/002 en conflicto y form-004 LIBRE")
    void elBarridoConLosMocksTerminaCompletado() {
        Barrido barrido = barridoService.ejecutar();

        assertThat(barrido.getEstado()).isEqualTo(EstadoBarrido.COMPLETADO);
        assertThat(barrido.getMensaje()).isEqualTo("Barrido completado exitosamente");
        assertThat(barrido.getTotalFormulas()).isEqualTo(3);
        assertThat(barrido.getTotalProcesadas()).isEqualTo(3);
        assertThat(barrido.getTotalConConflicto()).isEqualTo(2);
        assertThat(barrido.getTotalSinConflicto()).isEqualTo(1);
        assertThat(barrido.getNoProcesadas()).isZero();

        assertThat(estadoFormulaService.consultarEstado("form-001").estado())
                .isEqualTo(EstadoFormula.CONFLICTO_DETECTADO);
        assertThat(estadoFormulaService.consultarEstado("form-002").estado())
                .isEqualTo(EstadoFormula.CONFLICTO_DETECTADO);
        assertThat(estadoFormulaService.consultarEstado("form-004").estado()).isEqualTo(EstadoFormula.LIBRE);
        assertThat(estadoFormulaService.consultarEstado("form-003").estado()).isEqualTo(EstadoFormula.NO_PROCESADO);
    }

    @Test
    @DisplayName("HU-02: la búsqueda manual con los mocks cubre conflicto, sin conflicto, descontinuada e inexistente")
    void laBusquedaManualConLosMocksCubreTodosLosCasos() throws Exception {
        buscar("form-001").andExpect(status().isOk()).andExpect(jsonPath("$.conflictos.length()").value(2));
        buscar("form-002").andExpect(status().isOk()).andExpect(jsonPath("$.conflictos.length()").value(1));
        buscar("form-004").andExpect(status().isOk())
                .andExpect(jsonPath("$.conflictos.length()").value(0))
                .andExpect(jsonPath("$.mensaje").value("No se detectaron conflictos relacionados con su búsqueda"));
        buscar("form-003").andExpect(status().isConflict());
        buscar("form-999").andExpect(status().isNotFound());
    }

    @Test
    @DisplayName("HU-03: evalúa en segundo plano, envía el dictamen y guarda COMPLETADA")
    void laEvaluacionAutomaticaConMocksEnviaElDictamen() throws Exception {
        mockMvc.perform(post("/api/v1/patentes/evaluar-formula")
                        .header("Authorization", "Bearer " + jwtProvider.generarToken(USUARIO, Rol.SERVICIO))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"formulaId\":\"form-001\",\"ticketEvaluacionId\":\"tck-001\"}"))
                .andExpect(status().isAccepted())
                .andExpect(jsonPath("$.ticketEvaluacionId").value("tck-001"));

        String estado = esperarEstadoEvaluacion("tck-001");

        assertThat(estado).isEqualTo(EstadoEvaluacion.COMPLETADA.name());
        assertThat(jdbc.queryForObject(
                "SELECT dictamen FROM evaluacion_formula WHERE ticket = ?", String.class, "tck-001"))
                .isEqualTo("INFRACCION");
        assertThat(jdbc.queryForObject(
                "SELECT intentos_callback FROM evaluacion_formula WHERE ticket = ?", Integer.class, "tck-001"))
                .isEqualTo(1);
        WIREMOCK.verify(1, postRequestedFor(urlPathEqualTo("/formulas/form-001/dictamen-patente"))
                .withRequestBody(matchingJsonPath("$.ticketEvaluacionId", equalTo("tck-001")))
                .withRequestBody(matchingJsonPath("$.resultado", equalTo("INFRACCION")))
                .withRequestBody(matchingJsonPath("$.patentesEnConflicto[0].conflictoId", matching("\\d{6}")))
                .withRequestBody(matchingJsonPath("$.patentesEnConflicto[0].titulo",
                        equalTo("Aleación de hierro, cobalto y níquel para cadenas de corte"))));
    }

    private String esperarEstadoEvaluacion(String ticket) throws InterruptedException {
        long limite = System.nanoTime() + Duration.ofSeconds(10).toNanos();
        String estado = null;
        while (System.nanoTime() < limite) {
            List<String> estados = jdbc.query(
                    "SELECT estado FROM evaluacion_formula WHERE ticket = ?",
                    (resultado, fila) -> resultado.getString(1), ticket);
            if (!estados.isEmpty()) {
                estado = estados.get(0);
                if (!EstadoEvaluacion.EN_PROCESO.name().equals(estado)) {
                    return estado;
                }
            }
            Thread.sleep(20);
        }
        return estado;
    }

    private org.springframework.test.web.servlet.ResultActions buscar(String formulaId) throws Exception {
        return mockMvc.perform(post("/api/v1/patentes/busqueda")
                .header("Authorization", "Bearer " + jwtProvider.generarToken(USUARIO, Rol.ADMINISTRADOR))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"formulaId\":\"" + formulaId + "\"}"));
    }
}
