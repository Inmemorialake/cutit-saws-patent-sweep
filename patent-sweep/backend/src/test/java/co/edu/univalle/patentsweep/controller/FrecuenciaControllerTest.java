package co.edu.univalle.patentsweep.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.anonymous;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import co.edu.univalle.patentsweep.config.JacksonConfig;
import co.edu.univalle.patentsweep.controller.dto.FrecuenciaBarridoRequestDTO;
import co.edu.univalle.patentsweep.controller.dto.FrecuenciaBarridoResponseDTO;
import co.edu.univalle.patentsweep.exception.FrecuenciaInvalidaException;
import co.edu.univalle.patentsweep.exception.GlobalExceptionHandler;
import co.edu.univalle.patentsweep.exception.PersistenciaConfiguracionException;
import co.edu.univalle.patentsweep.service.FrecuenciaBarridoService;
import java.time.LocalDateTime;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

/** Pruebas de la capa web de HU-06 (PUT /api/v1/patentes/configuracion/frecuencia). */
@WebMvcTest(FrecuenciaController.class)
@Import({FrecuenciaControllerTest.SeguridadTest.class, GlobalExceptionHandler.class, JacksonConfig.class})
@WithMockUser(username = "admin", roles = "ADMINISTRADOR")
class FrecuenciaControllerTest {

    private static final String RUTA = "/api/v1/patentes/configuracion/frecuencia";
    private static final String MENSAJE_EXITO = "Frecuencia de barrido actualizada correctamente";

    @Autowired
    private WebApplicationContext context;

    @MockitoBean
    private FrecuenciaBarridoService frecuenciaBarridoService;

    private MockMvc mockMvc;

    @BeforeEach
    void prepararMockMvc() {
        mockMvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
    }

    @Test
    @DisplayName("200: responde con el contrato del PB y la fecha dd/MM/yyyy HH:mm:ss")
    void deberiaResponder200() throws Exception {
        when(frecuenciaBarridoService.actualizarFrecuencia(any(), eq("admin"))).thenReturn(
                new FrecuenciaBarridoResponseDTO(12, "HORAS", LocalDateTime.of(2026, 10, 15, 10, 30), MENSAJE_EXITO));

        mockMvc.perform(solicitud("{\"valorFrecuencia\": 12, \"unidadTiempo\": \"HORAS\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.valorFrecuencia").value(12))
                .andExpect(jsonPath("$.unidadTiempo").value("HORAS"))
                .andExpect(jsonPath("$.fechaActualizacion").value("15/10/2026 10:30:00"))
                .andExpect(jsonPath("$.mensaje").value(MENSAJE_EXITO));
    }

    @Test
    @DisplayName("entrega al servicio el valor tal como llegó, para que distinga decimales y texto")
    void deberiaEntregarElValorSinConvertir() throws Exception {
        when(frecuenciaBarridoService.actualizarFrecuencia(any(), eq("admin")))
                .thenThrow(new FrecuenciaInvalidaException("La frecuencia debe ser un número entero positivo"));

        mockMvc.perform(solicitud("{\"valorFrecuencia\": 12.5, \"unidadTiempo\": \"HORAS\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("La frecuencia debe ser un número entero positivo"));

        ArgumentCaptor<FrecuenciaBarridoRequestDTO> recibida = ArgumentCaptor.forClass(FrecuenciaBarridoRequestDTO.class);
        verify(frecuenciaBarridoService).actualizarFrecuencia(recibida.capture(), eq("admin"));
        assertThat(recibida.getValue().valorFrecuencia().isIntegralNumber()).isFalse();
        assertThat(recibida.getValue().valorFrecuencia().doubleValue()).isEqualTo(12.5);
    }

    @Test
    @DisplayName("400: cuerpo ilegible")
    void deberiaResponder400ConCuerpoIlegible() throws Exception {
        mockMvc.perform(solicitud("no es json"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("El cuerpo de la petición no es válido"));
    }

    @Test
    @DisplayName("401: sin autenticación")
    void deberiaResponder401SinAutenticacion() throws Exception {
        mockMvc.perform(solicitud("{\"valorFrecuencia\": 1, \"unidadTiempo\": \"DIAS\"}").with(anonymous()))
                .andExpect(status().isUnauthorized());

        verifyNoInteractions(frecuenciaBarridoService);
    }

    @Test
    @DisplayName("403: el rol SERVICIO no puede cambiar la frecuencia")
    void deberiaResponder403SinRolAdministrador() throws Exception {
        mockMvc.perform(solicitud("{\"valorFrecuencia\": 1, \"unidadTiempo\": \"DIAS\"}")
                        .with(user("servicio").roles("SERVICIO")))
                .andExpect(status().isForbidden());

        verifyNoInteractions(frecuenciaBarridoService);
    }

    @Test
    @DisplayName("500: fallo de persistencia con el mensaje del PB y traceId")
    void deberiaResponder500() throws Exception {
        when(frecuenciaBarridoService.actualizarFrecuencia(any(), eq("admin"))).thenThrow(
                new PersistenciaConfiguracionException("No fue posible guardar la configuración de frecuencia",
                        new IllegalStateException("caída")));

        mockMvc.perform(solicitud("{\"valorFrecuencia\": 1, \"unidadTiempo\": \"DIAS\"}"))
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.detail").value("No fue posible guardar la configuración de frecuencia"));
    }

    @Test
    @DisplayName("pasa un usuario nulo cuando no hay Authentication en una invocación directa")
    void deberiaPasarUsuarioNuloSinAuthentication() {
        FrecuenciaController controlador = new FrecuenciaController(frecuenciaBarridoService);
        FrecuenciaBarridoRequestDTO solicitud = new FrecuenciaBarridoRequestDTO(null, "DIAS");
        FrecuenciaBarridoResponseDTO respuesta =
                new FrecuenciaBarridoResponseDTO(1, "DIAS", LocalDateTime.of(2026, 12, 2, 10, 0), MENSAJE_EXITO);
        when(frecuenciaBarridoService.actualizarFrecuencia(solicitud, null)).thenReturn(respuesta);

        ResponseEntity<FrecuenciaBarridoResponseDTO> resultado = controlador.actualizarFrecuencia(solicitud, null);

        assertThat(resultado.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(resultado.getBody()).isSameAs(respuesta);
    }

    private static MockHttpServletRequestBuilder solicitud(String cuerpo) {
        return put(RUTA).with(csrf()).contentType(MediaType.APPLICATION_JSON).content(cuerpo);
    }

    @EnableWebSecurity
    @EnableMethodSecurity
    static class SeguridadTest {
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
