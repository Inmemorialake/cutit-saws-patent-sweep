package co.edu.univalle.patentsweep.controller;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;

import co.edu.univalle.patentsweep.config.JacksonConfig;
import co.edu.univalle.patentsweep.controller.mapper.ConflictoMapper;
import co.edu.univalle.patentsweep.exception.FormulaNoEncontradaException;
import co.edu.univalle.patentsweep.exception.GlobalExceptionHandler;
import co.edu.univalle.patentsweep.exception.ListadoConflictosExceptionHandler;
import co.edu.univalle.patentsweep.exception.ServicioNoDisponibleException;
import co.edu.univalle.patentsweep.model.Conflicto;
import co.edu.univalle.patentsweep.model.Patente;
import co.edu.univalle.patentsweep.model.enums.EstadoConflicto;
import co.edu.univalle.patentsweep.service.ListadoConflictosService;
import co.edu.univalle.patentsweep.service.ListadoConflictosService.CampoOrden;
import co.edu.univalle.patentsweep.service.ListadoConflictosService.Orden;
import io.github.resilience4j.circuitbreaker.CallNotPermittedException;
import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.context.annotation.Bean;
import org.springframework.http.HttpStatus;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

/** Criterios de aceptación de HU-07 vistos desde el contrato REST: códigos HTTP, JSON y mensajes exactos. */
@WebMvcTest(ConflictoController.class)
@Import({ConflictoControllerTest.ConfiguracionSeguridadTest.class, GlobalExceptionHandler.class,
        ListadoConflictosExceptionHandler.class, JacksonConfig.class, ConflictoMapper.class})
@WithMockUser(username = "ingeniera", roles = "ADMINISTRADOR")
class ConflictoControllerTest {

    private static final String RUTA = "/api/v1/patentes/conflictos";
    private static final String MENSAJE_VACIO = "No se encontraron conflictos con los filtros aplicados";

    @Autowired
    private WebApplicationContext context;

    private MockMvc mockMvc;

    @MockitoBean
    private ListadoConflictosService listadoConflictosService;

    @BeforeEach
    void prepararMockMvc() {
        this.mockMvc = MockMvcBuilders.webAppContextSetup(context)
                .apply(springSecurity())
                .build();
    }

    @Test
    @DisplayName("200: sin filtros devuelve la página 1 con el formato del PB")
    void deberiaResponder200SinFiltros() throws Exception {
        when(listadoConflictosService.listar(null, null, 1, Orden.PREDETERMINADO))
                .thenReturn(new PageImpl<>(List.of(conflicto()), PageRequest.of(0, 20), 27));

        mockMvc.perform(solicitud())
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.pagina").value(1))
                .andExpect(jsonPath("$.totalPaginas").value(2))
                .andExpect(jsonPath("$.totalConflictos").value(27))
                .andExpect(jsonPath("$.conflictos.length()").value(1))
                .andExpect(jsonPath("$.conflictos[0].conflictoId").value("123456"))
                .andExpect(jsonPath("$.conflictos[0].formulaId").value("form-001"))
                .andExpect(jsonPath("$.conflictos[0].versionFormula").value("2"))
                .andExpect(jsonPath("$.conflictos[0].esUltimaVersion").value(false))
                .andExpect(jsonPath("$.conflictos[0].patenteId").value("PAT-998822"))
                .andExpect(jsonPath("$.conflictos[0].tituloPatente").value("Aleación para cadenas de corte"))
                .andExpect(jsonPath("$.conflictos[0].estadoConflicto").value("DETECTADO"))
                .andExpect(jsonPath("$.conflictos[0].fechaDeteccion").value("15/10/2026 10:30:00"))
                .andExpect(jsonPath("$.mensaje").value("Listado de conflictos obtenido correctamente"));
    }

    @Test
    @DisplayName("200: pasa al servicio el estado, la fórmula y la página recibidos")
    void deberiaPasarLosFiltrosAlServicio() throws Exception {
        when(listadoConflictosService.listar(EstadoConflicto.DESCARTADO, "form-001", 2, Orden.PREDETERMINADO))
                .thenReturn(new PageImpl<>(List.of(conflicto()), PageRequest.of(1, 20), 21));

        mockMvc.perform(solicitud().param("estadoConflicto", "DESCARTADO").param("formulaId", "form-001")
                        .param("pagina", "2"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.pagina").value(2))
                .andExpect(jsonPath("$.totalPaginas").value(2));

        verify(listadoConflictosService).listar(EstadoConflicto.DESCARTADO, "form-001", 2, Orden.PREDETERMINADO);
    }

    @Test
    @DisplayName("200: un filtro enviado vacío equivale a no enviarlo")
    void deberiaTratarUnFiltroVacioComoAusente() throws Exception {
        when(listadoConflictosService.listar(null, null, 1, Orden.PREDETERMINADO))
                .thenReturn(new PageImpl<>(List.of(conflicto()), PageRequest.of(0, 20), 1));

        mockMvc.perform(solicitud().param("estadoConflicto", "").param("formulaId", ""))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalConflictos").value(1));

        verify(listadoConflictosService).listar(null, null, 1, Orden.PREDETERMINADO);
    }

    @Test
    @DisplayName("200: sin resultados devuelve conflictos [] y el mensaje del PB")
    void deberiaResponderListaVaciaConElMensajeDelPb() throws Exception {
        when(listadoConflictosService.listar(EstadoConflicto.DESCARTADO, null, 1, Orden.PREDETERMINADO))
                .thenReturn(new PageImpl<>(List.of(), PageRequest.of(0, 20), 0));

        mockMvc.perform(solicitud().param("estadoConflicto", "DESCARTADO"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.conflictos").isEmpty())
                .andExpect(jsonPath("$.totalConflictos").value(0))
                .andExpect(jsonPath("$.mensaje").value(MENSAJE_VACIO));
    }

    @Test
    @DisplayName("200: una página mayor al total devuelve la lista vacía y el mensaje del PB, no un error")
    void deberiaResponderListaVaciaConUnaPaginaFueraDeRango() throws Exception {
        when(listadoConflictosService.listar(null, null, 5, Orden.PREDETERMINADO))
                .thenReturn(new PageImpl<>(List.of(), PageRequest.of(4, 20), 27));

        mockMvc.perform(solicitud().param("pagina", "5"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.pagina").value(5))
                .andExpect(jsonPath("$.totalPaginas").value(2))
                .andExpect(jsonPath("$.conflictos").isEmpty())
                .andExpect(jsonPath("$.mensaje").value(MENSAJE_VACIO));
    }

    @ParameterizedTest(name = "400: estadoConflicto = \"{0}\"")
    @ValueSource(strings = {"RESUELTO", "detectado", " DETECTADO", "DETECTADO,DESCARTADO"})
    @DisplayName("400: el estado no pertenece al catálogo")
    void deberiaResponder400ConUnEstadoInvalido(String estado) throws Exception {
        mockMvc.perform(solicitud().param("estadoConflicto", estado))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("El estado de conflicto indicado no es válido"));
    }

    @ParameterizedTest(name = "400: formulaId = \"{0}\"")
    @ValueSource(strings = {"FORM-1", "form-12", "form-1234", "form-abc", " form-001"})
    @DisplayName("400: la fórmula no cumple el formato form-NNN")
    void deberiaResponder400ConUnaFormulaInvalida(String formulaId) throws Exception {
        mockMvc.perform(solicitud().param("formulaId", formulaId))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("El identificador de la fórmula no es válido"));
    }

    @ParameterizedTest(name = "400: pagina = \"{0}\"")
    @ValueSource(strings = {"0", "-1", "abc", "1.5", "01", "99999999999"})
    @DisplayName("400: la página no es un entero mayor o igual a 1")
    void deberiaResponder400ConUnaPaginaInvalida(String pagina) throws Exception {
        mockMvc.perform(solicitud().param("pagina", pagina))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("El número de página no es válido"));
    }

    @Test
    @DisplayName("404: la fórmula filtrada no existe en Materiales")
    void deberiaResponder404CuandoLaFormulaNoExiste() throws Exception {
        when(listadoConflictosService.listar(null, "form-404", 1, Orden.PREDETERMINADO)).thenThrow(new FormulaNoEncontradaException());

        mockMvc.perform(solicitud().param("formulaId", "form-404"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.detail").value("La fórmula consultada no fue encontrada"));
    }

    @Test
    @DisplayName("503: Materiales no responde a tiempo")
    void deberiaResponder503CuandoMaterialesNoResponde() throws Exception {
        when(listadoConflictosService.listar(null, "form-001", 1, Orden.PREDETERMINADO))
                .thenThrow(new ServicioNoDisponibleException("timeout"));

        mockMvc.perform(solicitud().param("formulaId", "form-001"))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.detail").value("No fue posible verificar la fórmula. Intente nuevamente"));
    }

    @Test
    @DisplayName("503: circuit breaker abierto de Materiales")
    void deberiaResponder503ConElCircuitBreakerAbierto() throws Exception {
        CircuitBreaker abierto = CircuitBreaker.ofDefaults("materialesVerificacion");
        when(listadoConflictosService.listar(null, "form-001", 1, Orden.PREDETERMINADO))
                .thenThrow(CallNotPermittedException.createCallNotPermittedException(abierto));

        mockMvc.perform(solicitud().param("formulaId", "form-001"))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.detail").value("No fue posible verificar la fórmula. Intente nuevamente"));
    }

    @Test
    @DisplayName("500: un fallo de la base de datos no expone detalles técnicos")
    void deberiaResponder500SinDetallesTecnicos() throws Exception {
        when(listadoConflictosService.listar(null, null, 1, Orden.PREDETERMINADO)).thenThrow(new IllegalStateException("detalle interno"));

        mockMvc.perform(solicitud())
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.detail").value("No fue posible obtener el listado de conflictos"))
                .andExpect(content().string(not(containsString("detalle interno"))));
    }

    @Test
    @DisplayName("200: pasa el orden pedido y marca la versión vista en la última revisión")
    void deberiaOrdenarYMarcarLaUltimaVersion() throws Exception {
        var orden = new Orden(CampoOrden.VERSION, true);
        when(listadoConflictosService.listar(null, null, 1, orden))
                .thenReturn(new PageImpl<>(List.of(conflicto()), PageRequest.of(0, 20), 1));
        when(listadoConflictosService.ultimasVersiones(anyCollection()))
                .thenReturn(Map.of("form-001", "2"));

        mockMvc.perform(solicitud().param("ordenarPor", "version").param("direccion", "asc"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.conflictos[0].esUltimaVersion").value(true));

        verify(listadoConflictosService).listar(null, null, 1, orden);
    }

    @Test
    @DisplayName("200: ordenarPor=conflictoId pide ese orden, descendente por defecto")
    void deberiaOrdenarPorConflictoId() throws Exception {
        var orden = new Orden(CampoOrden.CONFLICTO_ID, false);
        when(listadoConflictosService.listar(null, null, 1, orden))
                .thenReturn(new PageImpl<>(List.of(), PageRequest.of(0, 20), 0));

        mockMvc.perform(solicitud().param("ordenarPor", "conflictoId")).andExpect(status().isOk());

        verify(listadoConflictosService).listar(null, null, 1, orden);
    }

    @Test
    @DisplayName("400: columna o sentido de orden fuera del catálogo")
    void deberiaResponder400ConUnOrdenInvalido() throws Exception {
        mockMvc.perform(solicitud().param("ordenarPor", "titulo"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("El criterio de orden no es válido"));
        mockMvc.perform(solicitud().param("direccion", "arriba"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("La dirección de orden no es válida"));
    }

    @Test
    @DisplayName("403: rechaza petición cuando el usuario tiene rol SERVICIO")
    void deberiaResponder403CuandoTieneRolServicio() throws Exception {
        mockMvc.perform(solicitud().with(user("servicio").roles("SERVICIO")))
                .andExpect(status().isForbidden());

        verifyNoInteractions(listadoConflictosService);
    }

    private static Conflicto conflicto() {
        Patente patente = Patente.builder().codigoPatente("PAT-998822")
                .titulo("Aleación para cadenas de corte").build();
        return Conflicto.builder().conflictoId(123456L).formulaId("form-001").versionFormula("2").patente(patente)
                .estado(EstadoConflicto.DETECTADO)
                .fechaDeteccion(LocalDateTime.of(2026, 10, 15, 10, 30, 0)).build();
    }

    private static MockHttpServletRequestBuilder solicitud() {
        return get(RUTA)
                .principal(new UsernamePasswordAuthenticationToken("supervisor", null))
                .accept(MediaType.APPLICATION_JSON);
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
