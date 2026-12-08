package co.edu.univalle.patentsweep.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.content;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withBadRequest;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withResourceNotFound;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withServerError;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.PropertyNamingStrategies;
import co.edu.univalle.patentsweep.exception.FormulaNoEncontradaException;
import co.edu.univalle.patentsweep.exception.IntegracionExternaException;
import co.edu.univalle.patentsweep.exception.ServicioNoDisponibleException;
import co.edu.univalle.patentsweep.integration.dto.DictamenPatenteDTO;
import co.edu.univalle.patentsweep.integration.dto.FormulaExternaDTO;
import co.edu.univalle.patentsweep.integration.dto.FormulaResumenDTO;
import java.io.IOException;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;
import java.util.stream.IntStream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.boot.env.YamlPropertySourceLoader;
import org.springframework.core.env.PropertySource;
import org.springframework.core.io.ClassPathResource;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

class MaterialesClientTest {

    private static final String URL = "http://materiales.test/formulas/form-001";

    private MockRestServiceServer servidor;
    private MaterialesClient cliente;
    private ResilientExternalCallExecutor llamadas;

    @BeforeEach
    void preparar() {
        RestClient.Builder constructor = RestClient.builder().baseUrl("http://materiales.test");
        servidor = MockRestServiceServer.bindTo(constructor).build();
        llamadas = Mockito.mock(ResilientExternalCallExecutor.class);
        Mockito.doAnswer(invocacion -> ((Supplier<?>) invocacion.getArgument(0)).get())
                .when(llamadas).ejecutarMateriales(Mockito.any());
        Mockito.doAnswer(invocacion -> ((Supplier<?>) invocacion.getArgument(0)).get())
                .when(llamadas).ejecutarVerificacionMateriales(Mockito.any());
        Mockito.doAnswer(invocacion -> ((Supplier<?>) invocacion.getArgument(0)).get())
                .when(llamadas).ejecutarMaterialesDictamen(Mockito.any());
        cliente = new MaterialesClient(constructor.build(), llamadas, "/formulas/{codigo}/dictamen-patente");
    }

    @Test
    @DisplayName("Traduce el detalle de la fórmula con sus componentes")
    void deberiaObtenerLaFormulaConSusComponentes() {
        // Arrange
        String json = """
                {"codigo":"form-001","nombre":"Aleación Cuchilla Diamante A",
                 "aplicacionTecnica":"Cadena de corte","version":"2","estado":"APROBADA",
                 "campoDesconocido":"se ignora",
                 "componentes":[{"skuMaterial":"mat-001","nombreMaterial":"Hierro","porcentaje":60.5}]}""";
        servidor.expect(requestTo(URL)).andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess(json, MediaType.APPLICATION_JSON));

        // Act
        FormulaExternaDTO formula = cliente.obtenerFormula("form-001");

        // Assert
        assertThat(formula.codigo()).isEqualTo("form-001");
        assertThat(formula.estaDescontinuada()).isFalse();
        assertThat(formula.componentes()).hasSize(1);
        assertThat(formula.componentes().get(0).nombreMaterial()).isEqualTo("Hierro");
        servidor.verify();
    }

    @Test
    @DisplayName("Mapea la respuesta real de Materiales con formulaId y componentes por cantidad")
    void deberiaMapearLaRespuestaRealDeMateriales() {
        String json = """
                {"formulaId":"form-001","nombre":"Prueba Mezcla Celula",
                 "aplicacionTecnica":"Corte acero 1045","version":1,"estado":"EVALUANDO_PATENTE",
                 "componentes":[{"sku":"MP-00003","nombre":"PRUEBA C1 Acero A",
                 "cantidad":2.125,"unidadMedida":"kg"}]}""";
        servidor.expect(requestTo(URL)).andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess(json, MediaType.APPLICATION_JSON));

        FormulaExternaDTO formula = cliente.obtenerFormula("form-001");

        assertThat(formula.codigo()).isEqualTo("form-001");
        assertThat(formula.versionRegistrada()).isEqualTo("1");
        assertThat(formula.componentes()).singleElement().satisfies(componente -> {
            assertThat(componente.skuMaterial()).isEqualTo("MP-00003");
            assertThat(componente.nombreMaterial()).isEqualTo("PRUEBA C1 Acero A");
            assertThat(componente.cantidad()).isEqualByComparingTo("2.125");
            assertThat(componente.unidadMedida()).isEqualTo("kg");
        });
        assertThat(formula.foto().get("componentes")).isEqualTo(List.of(Map.of(
                "skuMaterial", "MP-00003",
                "nombreMaterial", "PRUEBA C1 Acero A",
                "cantidad", new BigDecimal("2.125"),
                "unidadMedida", "kg")));
        servidor.verify();
    }

    @Test
    @DisplayName("La verificación de HU-04 usa la política de 5 s sin reintentos y lee la misma fórmula")
    void deberiaVerificarLaFormulaConLaPoliticaCorta() {
        // Arrange
        servidor.expect(requestTo(URL))
                .andRespond(withSuccess("{\"codigo\":\"form-001\",\"version\":\"3\",\"estado\":\"APROBADA\"}",
                        MediaType.APPLICATION_JSON));

        // Act
        FormulaExternaDTO formula = cliente.verificarFormula("form-001");

        // Assert
        assertThat(formula.versionRegistrada()).isEqualTo("3");
        Mockito.verify(llamadas).ejecutarVerificacionMateriales(Mockito.any());
        Mockito.verify(llamadas, Mockito.never()).ejecutarMateriales(Mockito.any());
        servidor.verify();
    }

    @Test
    @DisplayName("Envía el dictamen con el contrato de Materiales")
    void deberiaEnviarElDictamenDePatente() {
        servidor.expect(requestTo("http://materiales.test/formulas/form-001/dictamen-patente"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(content().json("""
                        {
                          "ticketEvaluacionId": "tck-001",
                          "resultado": "INFRACCION",
                          "patentesEnConflicto": [
                            {
                              "conflictoId": "100001",
                              "titulo": "Aleación de hierro"
                            }
                          ]
                        }
                        """, true))
                .andRespond(withSuccess());
        DictamenPatenteDTO dictamen = new DictamenPatenteDTO("tck-001", "INFRACCION",
                List.of(new DictamenPatenteDTO.PatenteEnConflictoDTO("100001", "Aleación de hierro")));

        cliente.enviarDictamen("form-001", dictamen, () -> { });

        Mockito.verify(llamadas).ejecutarMaterialesDictamen(Mockito.any());
        servidor.verify();
    }

    @Test
    @DisplayName("mantiene los nombres camelCase del contrato aunque cambie la estrategia Jackson")
    void deberiaMantenerLosNombresDelContratoEnElDictamen() throws Exception {
        ObjectMapper mapper = new ObjectMapper().setPropertyNamingStrategy(PropertyNamingStrategies.SNAKE_CASE);
        DictamenPatenteDTO dictamen = new DictamenPatenteDTO("tck-006", "INFRACCION",
                List.of(new DictamenPatenteDTO.PatenteEnConflictoDTO("100001", "Aleación de hierro")));

        String json = mapper.writeValueAsString(dictamen);

        assertThat(json).isEqualTo("""
                {"ticketEvaluacionId":"tck-006","resultado":"INFRACCION","patentesEnConflicto":[{"conflictoId":"100001","titulo":"Aleación de hierro"}]}
                """.strip());
    }

    @Test
    @DisplayName("Los rechazos HTTP 400, 404 y 409 no se traducen como fallos reintentables")
    void deberiaTraducirLosRechazosDelDictamenSinReintento() {
        DictamenPatenteDTO dictamen = dictamenDePrueba();
        List<HttpStatus> estados = List.of(HttpStatus.BAD_REQUEST, HttpStatus.NOT_FOUND, HttpStatus.CONFLICT);
        for (int i = 0; i < estados.size(); i++) {
            servidor.expect(requestTo("http://materiales.test/formulas/form-001/dictamen-patente"))
                    .andExpect(method(HttpMethod.POST))
                    .andRespond(withStatus(estados.get(i)));
        }

        for (HttpStatus estado : estados) {
            assertThatThrownBy(() -> cliente.enviarDictamen("form-001", dictamen, () -> { }))
                    .isInstanceOf(IntegracionExternaException.class)
                    .hasMessageContaining("HTTP " + estado.value());
        }
        servidor.verify();
    }

    @Test
    @DisplayName("incluye el detalle de Materiales al rechazar el dictamen")
    void deberiaConservarElDetalleDelRechazoDelDictamen() {
        servidor.expect(requestTo("http://materiales.test/formulas/form-001/dictamen-patente"))
                .andExpect(method(HttpMethod.POST))
                .andRespond(withStatus(HttpStatus.BAD_REQUEST)
                        .header("X-Trace-Id", "traza-materiales")
                        .contentType(MediaType.APPLICATION_JSON)
                        .body("""
                                {"mensaje":"El ticket no corresponde a la evaluación activa",
                                 "traceId":"traza-materiales"}
                                """));

        assertThatThrownBy(() -> cliente.enviarDictamen("form-001", dictamenDePrueba(), () -> { }))
                .isInstanceOf(IntegracionExternaException.class)
                .hasMessageContaining("El ticket no corresponde a la evaluación activa")
                .hasMessageContaining("traza-materiales");
        servidor.verify();
    }

    @Test
    @DisplayName("Un 5xx al enviar el dictamen se traduce a fallo reintentable")
    void deberiaTraducirElErrorDeServidorDelDictamen() {
        servidor.expect(requestTo("http://materiales.test/formulas/form-001/dictamen-patente"))
                .andRespond(withServerError());

        assertThatThrownBy(() -> cliente.enviarDictamen("form-001", dictamenDePrueba(), () -> { }))
                .isInstanceOf(ServicioNoDisponibleException.class)
                .hasMessageContaining("HTTP 500");
    }

    @Test
    @DisplayName("Una fórmula DESCONTINUADA se reconoce")
    void deberiaReconocerUnaFormulaDescontinuada() {
        // Arrange
        servidor.expect(requestTo(URL))
                .andRespond(withSuccess("{\"codigo\":\"form-001\",\"estado\":\"DESCONTINUADA\"}",
                        MediaType.APPLICATION_JSON));

        // Act
        FormulaExternaDTO formula = cliente.obtenerFormula("form-001");

        // Assert
        assertThat(formula.estaDescontinuada()).isTrue();
    }

    @Test
    @DisplayName("404 de Materiales se traduce a fórmula no encontrada")
    void deberiaTraducirElNotFound() {
        // Arrange
        servidor.expect(requestTo(URL)).andRespond(withResourceNotFound());

        // Act / Assert
        assertThatThrownBy(() -> cliente.obtenerFormula("form-001")).isInstanceOf(FormulaNoEncontradaException.class);
    }

    @Test
    @DisplayName("Otro 4xx se traduce a un error de integración que no se reintenta")
    void deberiaTraducirOtrosErrores4xx() {
        // Arrange
        servidor.expect(requestTo(URL)).andRespond(withBadRequest());

        // Act / Assert
        assertThatThrownBy(() -> cliente.obtenerFormula("form-001")).isInstanceOf(IntegracionExternaException.class);
    }

    @Test
    @DisplayName("Un 5xx se traduce a servicio no disponible (reintentable)")
    void deberiaTraducirElErrorDelServidor() {
        // Arrange
        servidor.expect(requestTo(URL)).andRespond(withServerError());

        // Act / Assert
        assertThatThrownBy(() -> cliente.obtenerFormula("form-001"))
                .isInstanceOf(ServicioNoDisponibleException.class)
                .hasMessage("No se pudo comunicar con el servicio de Materiales/Fórmulas");
    }

    @Test
    @DisplayName("Un fallo de red o timeout se traduce a servicio no disponible")
    void deberiaTraducirUnFalloDeRed() {
        // Arrange
        servidor.expect(requestTo(URL)).andRespond(solicitud -> {
            throw new IOException("Read timed out");
        });

        // Act / Assert
        assertThatThrownBy(() -> cliente.obtenerFormula("form-001")).isInstanceOf(ServicioNoDisponibleException.class);
    }

    @Test
    @DisplayName("Una respuesta vacía se trata como servicio no disponible")
    void deberiaTratarUnaRespuestaVaciaComoServicioNoDisponible() {
        // Arrange
        servidor.expect(requestTo(URL)).andRespond(withSuccess("", MediaType.APPLICATION_JSON));

        // Act / Assert
        assertThatThrownBy(() -> cliente.obtenerFormula("form-001")).isInstanceOf(ServicioNoDisponibleException.class);
    }

    @Test
    @DisplayName("Un contenido ilegible se traduce a error de integración")
    void deberiaTraducirUnContenidoIlegible() {
        // Arrange
        servidor.expect(requestTo(URL)).andRespond(withSuccess("esto no es json", MediaType.APPLICATION_JSON));

        // Act / Assert
        assertThatThrownBy(() -> cliente.obtenerFormula("form-001")).isInstanceOf(IntegracionExternaException.class);
    }

    @Test
    @DisplayName("Acumula páginas de 50 hasta recibir la lista vacía")
    void deberiaListarFormulasAprobadasHastaLaPaginaVacia() {
        int[] cantidades = {50, 50, 3, 0};
        for (int pagina = 1; pagina <= cantidades.length; pagina++) {
            servidor.expect(requestTo("http://materiales.test/formulas/aprobadas?pagina=" + pagina
                    + "&tamanoPagina=50"))
                    .andExpect(method(HttpMethod.GET))
                    .andRespond(withSuccess(paginaJson(cantidades[pagina - 1], pagina), MediaType.APPLICATION_JSON));
        }

        List<FormulaResumenDTO> formulas = cliente.listarAprobadas();

        assertThat(formulas).hasSize(103);
        assertThat(formulas.get(0).codigo()).isEqualTo("form-001");
        assertThat(formulas.get(102).codigo()).isEqualTo("form-103");
        servidor.verify();
    }

    @Test
    @DisplayName("Lee la página real de Materiales: formulaId, fecha ISO y campos que no usa")
    void deberiaLeerLaPaginaRealDeMateriales() {
        String respuestaReal = """
                {"pagina":1,"tamanoPagina":50,"totalRegistros":1,"totalPaginas":1,
                 "formulas":[{"formulaId":"form-002","nombre":"Mezcla demo de corte noviembre",
                   "aplicacionTecnica":"Corte de acero 1045","version":1,"estado":"APROBADA",
                   "fechaUltimaActualizacion":"2026-12-02T15:14:15.223848Z",
                   "componentes":[{"sku":"MP-00003","nombre":"PRUEBA C1 Acero A","cantidad":2.125,
                                   "unidadMedida":"kg"}]}],
                 "mensaje":null}
                """;
        servidor.expect(requestTo("http://materiales.test/formulas/aprobadas?pagina=1&tamanoPagina=50"))
                .andRespond(withSuccess(respuestaReal, MediaType.APPLICATION_JSON));
        servidor.expect(requestTo("http://materiales.test/formulas/aprobadas?pagina=2&tamanoPagina=50"))
                .andRespond(withSuccess(
                        "{\"pagina\":2,\"tamanoPagina\":50,\"totalRegistros\":1,\"totalPaginas\":1,\"formulas\":[]}",
                        MediaType.APPLICATION_JSON));

        List<FormulaResumenDTO> formulas = cliente.listarAprobadas();

        assertThat(formulas).hasSize(1);
        assertThat(formulas.get(0).codigo()).isEqualTo("form-002");
        assertThat(formulas.get(0).aplicacionTecnica()).isEqualTo("Corte de acero 1045");
        assertThat(formulas.get(0).estado()).isEqualTo("APROBADA");
        servidor.verify();
    }

    @Test
    @DisplayName("Detiene el listado si la respuesta tiene cuerpo vacío o null")
    void deberiaDetenerElListadoCuandoLaRespuestaEsNull() {
        servidor.expect(requestTo("http://materiales.test/formulas/aprobadas?pagina=1&tamanoPagina=50"))
                .andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess("", MediaType.APPLICATION_JSON));

        List<FormulaResumenDTO> formulas = cliente.listarAprobadas();

        assertThat(formulas).isEmpty();
        servidor.verify();
    }

    @Test
    @DisplayName("Traduce RestClientException genérica al listar a error de integración")
    void deberiaTraducirRestClientExceptionGenericaAlListar() {
        servidor.expect(requestTo("http://materiales.test/formulas/aprobadas?pagina=1&tamanoPagina=50"))
                .andExpect(method(HttpMethod.GET))
                .andRespond(solicitud -> {
                    throw new RestClientException("Fallo genérico de cliente");
                });

        assertThatThrownBy(() -> cliente.listarAprobadas())
                .isInstanceOf(IntegracionExternaException.class)
                .hasMessage("Respuesta ilegible de Materiales/Fórmulas");
        servidor.verify();
    }

    @Test
    @DisplayName("Un 400 al listar se traduce a error de integración")
    void deberiaTraducirElErrorDeListado4xx() {
        servidor.expect(requestTo("http://materiales.test/formulas/aprobadas?pagina=1&tamanoPagina=50"))
                .andRespond(withBadRequest());

        assertThatThrownBy(() -> cliente.listarAprobadas()).isInstanceOf(IntegracionExternaException.class);
    }

    @Test
    @DisplayName("Un 500 al listar se traduce a servicio no disponible")
    void deberiaTraducirElErrorDeListado5xx() {
        servidor.expect(requestTo("http://materiales.test/formulas/aprobadas?pagina=1&tamanoPagina=50"))
                .andRespond(withServerError());

        assertThatThrownBy(() -> cliente.listarAprobadas())
                .isInstanceOf(ServicioNoDisponibleException.class)
                .hasMessage("No se pudo comunicar con el servicio de Materiales/Fórmulas");
    }

    @Test
    @DisplayName("La configuración define 3 intentos, 5 s de espera, 20 s por intento y 70 s en total")
    void deberiaLeerLaConfiguracionDeResiliencia() throws IOException {
        PropertySource<?> configuracion = new YamlPropertySourceLoader()
                .load("application", new ClassPathResource("application.yml")).get(0);

        assertThat(configuracion.getProperty("resilience4j.retry.instances.materiales.max-attempts"))
                .isEqualTo(3);
        assertThat(configuracion.getProperty("resilience4j.retry.instances.materiales.wait-duration"))
                .isEqualTo("5s");
        assertThat(configuracion.getProperty("resilience4j.timelimiter.instances.materiales.timeout-duration"))
                .isEqualTo("70s");
        assertThat(configuracion.getProperty("patentsweep.http.timeout-lectura-segundos")).isEqualTo(20);
        assertThat(configuracion.getProperty("resilience4j.timelimiter.instances.materiales.cancel-running-future"))
                .isEqualTo(true);
    }

    @Test
    @DisplayName("La verificación de HU-04 se configura con 5 s de límite y un solo intento")
    void deberiaLeerLaConfiguracionDeLaVerificacion() throws IOException {
        PropertySource<?> configuracion = new YamlPropertySourceLoader()
                .load("application", new ClassPathResource("application.yml")).get(0);

        assertThat(configuracion.getProperty("resilience4j.retry.instances.materialesVerificacion.max-attempts"))
                .isEqualTo(1);
        assertThat(configuracion
                .getProperty("resilience4j.timelimiter.instances.materialesVerificacion.timeout-duration"))
                .isEqualTo("5s");
    }

    @Test
    @DisplayName("El dictamen tiene ruta configurable y una política de tres intentos")
    void deberiaLeerLaConfiguracionDelDictamen() throws IOException {
        PropertySource<?> configuracion = new YamlPropertySourceLoader()
                .load("application", new ClassPathResource("application.yml")).get(0);

        assertThat(configuracion.getProperty("patentsweep.materiales.ruta-dictamen"))
                .isEqualTo("${MATERIALES_DICTAMEN_PATH:/formulas/{codigo}/dictamen-patente}");
        assertThat(configuracion.getProperty("resilience4j.retry.instances.materialesDictamen.max-attempts"))
                .isEqualTo(3);
        assertThat(configuracion.getProperty("resilience4j.retry.instances.materialesDictamen.wait-duration"))
                .isEqualTo("5s");
        assertThat(configuracion.getProperty(
                "resilience4j.timelimiter.instances.materialesDictamen.timeout-duration")).isEqualTo("70s");
    }

    private static DictamenPatenteDTO dictamenDePrueba() {
        return new DictamenPatenteDTO("tck-001", "SIN_INFRACCION", List.of());
    }

    private static String paginaJson(int cantidad, int pagina) {
        int base = (pagina - 1) * 50;
        String filas = IntStream.rangeClosed(1, cantidad)
                .mapToObj(i -> "{\"formulaId\":\"form-" + String.format("%03d", base + i)
                        + "\",\"nombre\":\"Fórmula " + i + "\",\"aplicacionTecnica\":\"Corte\",\"version\":1,"
                        + "\"estado\":\"APROBADA\",\"fechaUltimaActualizacion\":\"2026-12-02T15:14:15.223848Z\","
                        + "\"componentes\":[{\"sku\":\"MP-1\",\"nombre\":\"Acero\",\"cantidad\":2.5,"
                        + "\"unidadMedida\":\"kg\"}]}")
                .reduce((a, b) -> a + "," + b)
                .orElse("");
        return "{\"pagina\":" + pagina + ",\"tamanoPagina\":50,\"totalRegistros\":103,\"totalPaginas\":3,"
                + "\"formulas\":[" + filas + "],\"mensaje\":null}";
    }
}
