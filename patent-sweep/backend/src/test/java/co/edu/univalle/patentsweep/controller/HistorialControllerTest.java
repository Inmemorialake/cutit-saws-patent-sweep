package co.edu.univalle.patentsweep.controller;

import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;

import co.edu.univalle.patentsweep.config.JacksonConfig;
import co.edu.univalle.patentsweep.controller.mapper.HistorialMapper;
import co.edu.univalle.patentsweep.exception.FormulaNoEncontradaException;
import co.edu.univalle.patentsweep.exception.GlobalExceptionHandler;
import co.edu.univalle.patentsweep.exception.HistorialExceptionHandler;
import co.edu.univalle.patentsweep.exception.ServicioNoDisponibleException;
import co.edu.univalle.patentsweep.model.RevisionFormula;
import co.edu.univalle.patentsweep.model.Usuario;
import co.edu.univalle.patentsweep.model.enums.OrigenRevision;
import co.edu.univalle.patentsweep.model.enums.ResultadoRevision;
import co.edu.univalle.patentsweep.service.HistorialConsultaService;
import io.github.resilience4j.circuitbreaker.CallNotPermittedException;
import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import java.time.LocalDateTime;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.context.annotation.Bean;
import org.springframework.http.HttpStatus;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

/** Criterios de aceptación de HU-05 vistos desde el contrato REST: códigos HTTP y mensajes exactos. */
@WebMvcTest(HistorialController.class)
@Import({HistorialControllerTest.ConfiguracionSeguridadTest.class, GlobalExceptionHandler.class,
        HistorialExceptionHandler.class, JacksonConfig.class, HistorialMapper.class})
@WithMockUser(username = "ingeniera", roles = "ADMINISTRADOR")
class HistorialControllerTest {

    private static final String RUTA = "/api/v1/patentes/historial";
    private static final LocalDateTime FECHA = LocalDateTime.of(2026, 10, 15, 10, 30);

    @Autowired
    private WebApplicationContext context;

    private MockMvc mockMvc;

    @MockitoBean
    private HistorialConsultaService historialService;

    @BeforeEach
    void prepararMockMvc() {
        this.mockMvc = MockMvcBuilders.webAppContextSetup(context)
                .apply(springSecurity())
                .build();
    }

    @Test
    @DisplayName("200: devuelve la página del historial con fecha, origen, resultado y usuario")
    void deberiaResponder200ConElHistorialPaginado() throws Exception {
        when(historialService.consultar("form-001", 1))
                .thenReturn(new HistorialConsultaService.PaginaHistorial("form-001", 1, 3, 45,
                        List.of(revision(OrigenRevision.BUSQUEDA_MANUAL,
                                Usuario.builder().username("ingeniera").build()))));

        mockMvc.perform(solicitud("form-001", 1))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.formulaId").value("form-001"))
                .andExpect(jsonPath("$.pagina").value(1))
                .andExpect(jsonPath("$.totalPaginas").value(3))
                .andExpect(jsonPath("$.totalEventos").value(45))
                .andExpect(jsonPath("$.eventos[0].fechaEvento").value("15/10/2026 10:30:00"))
                .andExpect(jsonPath("$.eventos[0].tipoOrigen").value("BUSQUEDA_MANUAL"))
                .andExpect(jsonPath("$.eventos[0].resultado").value("CON_CONFLICTO"))
                .andExpect(jsonPath("$.eventos[0].usuarioResponsable").value("ingeniera"))
                .andExpect(jsonPath("$.mensaje").value("Historial consultado correctamente"));
    }

    @Test
    @DisplayName("200: sin eventos devuelve lista vacía y el mensaje del PB")
    void deberiaResponder200SinEventos() throws Exception {
        when(historialService.consultar("form-002", 1))
                .thenReturn(new HistorialConsultaService.PaginaHistorial("form-002", 1, 0, 0, List.of()));

        mockMvc.perform(solicitud("form-002", 1))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.eventos").isEmpty())
                .andExpect(jsonPath("$.mensaje")
                        .value("No se encontraron registros de historial para esta fórmula"));
    }

    @Test
    @DisplayName("200: una página posterior al total devuelve lista vacía y el mensaje del PB")
    void deberiaResponder200CuandoLaPaginaSuperaElTotal() throws Exception {
        when(historialService.consultar("form-001", 4))
                .thenReturn(new HistorialConsultaService.PaginaHistorial("form-001", 4, 3, 45, List.of()));

        mockMvc.perform(solicitud("form-001", 4))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.pagina").value(4))
                .andExpect(jsonPath("$.totalPaginas").value(3))
                .andExpect(jsonPath("$.eventos").isEmpty())
                .andExpect(jsonPath("$.mensaje")
                        .value("No se encontraron registros de historial para esta fórmula"));
    }

    @Test
    @DisplayName("400: formulaId sin el formato form-NNN")
    void deberiaResponder400ConFormatoInvalido() throws Exception {
        mockMvc.perform(solicitud("FORM-1", 1))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("El identificador de la fórmula no es válido"));
    }

    @Test
    @DisplayName("400: pagina menor que 1")
    void deberiaResponder400ConPaginaMenorAUno() throws Exception {
        mockMvc.perform(solicitud("form-001", 0))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("El número de página no es válido"));
    }

    @Test
    @DisplayName("400: pagina que no es un entero")
    void deberiaResponder400ConPaginaNoNumerica() throws Exception {
        mockMvc.perform(get(RUTA + "/form-001").param("pagina", "abc"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("El número de página no es válido"));
    }

    @Test
    @DisplayName("404: la fórmula consultada no existe en Materiales")
    void deberiaResponder404CuandoLaFormulaNoExiste() throws Exception {
        when(historialService.consultar("form-404", 1)).thenThrow(new FormulaNoEncontradaException());

        mockMvc.perform(solicitud("form-404", 1))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.detail").value("La fórmula consultada no fue encontrada"));
    }

    @Test
    @DisplayName("503: Materiales no responde a tiempo")
    void deberiaResponder503CuandoMaterialesNoResponde() throws Exception {
        when(historialService.consultar("form-001", 1))
                .thenThrow(new ServicioNoDisponibleException("timeout"));

        mockMvc.perform(solicitud("form-001", 1))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.detail").value("No fue posible verificar la fórmula. Intente nuevamente"));
    }

    @Test
    @DisplayName("503: circuit breaker abierto de Materiales")
    void deberiaResponder503ConCircuitBreakerAbierto() throws Exception {
        CircuitBreaker abierto = CircuitBreaker.ofDefaults("materialesVerificacion");
        when(historialService.consultar("form-001", 1))
                .thenThrow(CallNotPermittedException.createCallNotPermittedException(abierto));

        mockMvc.perform(solicitud("form-001", 1))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.detail").value("No fue posible verificar la fórmula. Intente nuevamente"));
    }

    @Test
    @DisplayName("500: un fallo interno no expone detalles técnicos")
    void deberiaResponder500ConUnFalloInterno() throws Exception {
        when(historialService.consultar(anyString(), anyInt()))
                .thenThrow(new IllegalStateException("detalle interno"));

        mockMvc.perform(solicitud("form-001", 1))
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.detail")
                        .value("No fue posible obtener el historial. Intente nuevamente"));
    }

    @Test
    @DisplayName("403: rechaza petición cuando el usuario tiene rol SERVICIO")
    void deberiaResponder403CuandoTieneRolServicio() throws Exception {
        mockMvc.perform(solicitud("form-001", 1).with(user("servicio").roles("SERVICIO")))
                .andExpect(status().isForbidden());

        verifyNoInteractions(historialService);
    }

    private static RevisionFormula revision(OrigenRevision origen, Usuario usuario) {
        return RevisionFormula.builder()
                .formulaId("form-001")
                .origen(origen)
                .resultado(ResultadoRevision.CON_CONFLICTO)
                .fechaRevision(FECHA)
                .usuario(usuario)
                .build();
    }

    private static MockHttpServletRequestBuilder solicitud(String formulaId, int pagina) {
        return get(RUTA + "/" + formulaId).param("pagina", String.valueOf(pagina));
    }

    @EnableWebSecurity
    @EnableMethodSecurity
    static class ConfiguracionSeguridadTest {
        @Bean
        SecurityFilterChain filtroSeguridadTest(HttpSecurity http) throws Exception {
            return http
                    .authorizeHttpRequests(auth -> auth.anyRequest().authenticated())
                    .exceptionHandling(ex -> ex.authenticationEntryPoint(
                            (request, response, authException) ->
                                    response.sendError(HttpStatus.UNAUTHORIZED.value(), "No autenticado")))
                    .build();
        }
    }
}
