package co.edu.univalle.patentsweep.controller;

import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;

import co.edu.univalle.patentsweep.config.JacksonConfig;
import co.edu.univalle.patentsweep.exception.ConflictoNoEncontradoException;
import co.edu.univalle.patentsweep.exception.ConflictoYaDescartadoException;
import co.edu.univalle.patentsweep.exception.DescarteExceptionHandler;
import co.edu.univalle.patentsweep.exception.GlobalExceptionHandler;
import co.edu.univalle.patentsweep.model.Conflicto;
import co.edu.univalle.patentsweep.model.enums.EstadoConflicto;
import co.edu.univalle.patentsweep.service.DescarteService;
import java.time.LocalDateTime;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.http.MediaType;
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

/** Criterios de aceptación de HU-09 vistos desde el contrato REST: códigos HTTP y mensajes exactos. */
@WebMvcTest(DescarteController.class)
@Import({DescarteControllerTest.ConfiguracionSeguridadTest.class, GlobalExceptionHandler.class,
        DescarteExceptionHandler.class, JacksonConfig.class})
@WithMockUser(username = "jperez", roles = "ADMINISTRADOR")
class DescarteControllerTest {

    private static final String MOTIVO = "La patente protege una aleación con titanio, que la fórmula no usa.";
    private static final String CUERPO = "{\"motivoDescarte\":\"" + MOTIVO + "\"}";
    private static final String MENSAJE_ID = "El identificador del conflicto no es válido";
    private static final String MENSAJE_MINIMO =
            "El motivo de descarte es obligatorio y debe tener al menos 10 caracteres";
    private static final String MENSAJE_MAXIMO = "El motivo de descarte no puede superar los 500 caracteres";

    @Autowired
    private WebApplicationContext context;

    private MockMvc mockMvc;

    @MockitoBean
    private DescarteService descarteService;

    @BeforeEach
    void prepararMockMvc() {
        this.mockMvc = MockMvcBuilders.webAppContextSetup(context)
                .apply(springSecurity())
                .build();
    }

    @Test
    @DisplayName("200: devuelve el conflicto DESCARTADO con el usuario del token y la fecha dd/MM/yyyy HH:mm:ss")
    void deberiaResponder200AlDescartar() throws Exception {
        when(descarteService.descartar(123456L, MOTIVO, "jperez")).thenReturn(Conflicto.builder()
                .conflictoId(123456L).estado(EstadoConflicto.DESCARTADO)
                .fechaDescarte(LocalDateTime.of(2026, 10, 15, 10, 30)).build());

        mockMvc.perform(solicitud("123456", CUERPO))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.conflictoId").value("123456"))
                .andExpect(jsonPath("$.estadoConflicto").value("DESCARTADO"))
                .andExpect(jsonPath("$.usuarioDescarte").value("jperez"))
                .andExpect(jsonPath("$.fechaDescarte").value("15/10/2026 10:30:00"))
                .andExpect(jsonPath("$.mensaje").value("Conflicto descartado correctamente"));
    }

    @Test
    @DisplayName("200: quita los espacios de los extremos del motivo antes de guardarlo")
    void deberiaRecortarElMotivo() throws Exception {
        when(descarteService.descartar(eq(123456L), eq(MOTIVO), anyString())).thenReturn(Conflicto.builder()
                .conflictoId(123456L).estado(EstadoConflicto.DESCARTADO).build());

        mockMvc.perform(solicitud("123456", "{\"motivoDescarte\":\"   " + MOTIVO + "  \"}"))
                .andExpect(status().isOk());
        verify(descarteService).descartar(123456L, MOTIVO, "jperez");
    }

    @Test
    @DisplayName("400: conflictoId con menos de 6 dígitos")
    void deberiaResponder400ConIdCorto() throws Exception {
        esperar400(solicitud("12345", CUERPO), MENSAJE_ID);
    }

    @Test
    @DisplayName("400: conflictoId no numérico")
    void deberiaResponder400ConIdNoNumerico() throws Exception {
        esperar400(solicitud("12a456", CUERPO), MENSAJE_ID);
    }

    @Test
    @DisplayName("400: motivoDescarte ausente")
    void deberiaResponder400SinMotivo() throws Exception {
        esperar400(solicitud("123456", "{}"), MENSAJE_MINIMO);
    }

    @Test
    @DisplayName("400: cuerpo ausente")
    void deberiaResponder400SinCuerpo() throws Exception {
        esperar400(patch("/api/v1/patentes/conflictos/123456/descarte").contentType(MediaType.APPLICATION_JSON),
                MENSAJE_MINIMO);
    }

    @Test
    @DisplayName("400: motivoDescarte con menos de 10 caracteres")
    void deberiaResponder400ConMotivoCorto() throws Exception {
        esperar400(solicitud("123456", "{\"motivoDescarte\":\"123456789\"}"), MENSAJE_MINIMO);
    }

    @Test
    @DisplayName("400: motivoDescarte con 10 caracteres solo gracias a los espacios")
    void deberiaResponder400ConMotivoDeEspacios() throws Exception {
        esperar400(solicitud("123456", "{\"motivoDescarte\":\"   corto    \"}"), MENSAJE_MINIMO);
    }

    @Test
    @DisplayName("400: motivoDescarte con más de 500 caracteres")
    void deberiaResponder400ConMotivoLargo() throws Exception {
        esperar400(solicitud("123456", "{\"motivoDescarte\":\"" + "a".repeat(501) + "\"}"), MENSAJE_MAXIMO);
    }

    @Test
    @DisplayName("200: acepta un motivo de exactamente 500 caracteres")
    void deberiaAceptarMotivoDe500() throws Exception {
        when(descarteService.descartar(anyLong(), anyString(), anyString())).thenReturn(Conflicto.builder()
                .conflictoId(123456L).estado(EstadoConflicto.DESCARTADO).build());

        mockMvc.perform(solicitud("123456", "{\"motivoDescarte\":\"" + "a".repeat(500) + "\"}"))
                .andExpect(status().isOk());
    }

    @Test
    @DisplayName("404: el conflicto no existe")
    void deberiaResponder404() throws Exception {
        when(descarteService.descartar(eq(999999L), anyString(), anyString()))
                .thenThrow(new ConflictoNoEncontradoException());

        mockMvc.perform(solicitud("999999", CUERPO))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.detail").value("El conflicto consultado no fue encontrado"));
    }

    @Test
    @DisplayName("409: el conflicto ya estaba DESCARTADO")
    void deberiaResponder409() throws Exception {
        when(descarteService.descartar(eq(123456L), anyString(), anyString()))
                .thenThrow(new ConflictoYaDescartadoException());

        mockMvc.perform(solicitud("123456", CUERPO))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("El conflicto ya fue descartado previamente"));
    }

    @Test
    @DisplayName("500: un fallo de la base responde el mensaje del PB sin detalles técnicos")
    void deberiaResponder500() throws Exception {
        when(descarteService.descartar(eq(123456L), anyString(), anyString()))
                .thenThrow(new DataAccessResourceFailureException("conexión caída"));

        mockMvc.perform(solicitud("123456", CUERPO))
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.detail").value("No fue posible descartar el conflicto. Intente nuevamente"));
    }

    @Test
    @DisplayName("405: otro método HTTP sobre la ruta del descarte")
    void deberiaResponder405ConOtroMetodo() throws Exception {
        mockMvc.perform(get("/api/v1/patentes/conflictos/123456/descarte"))
                .andExpect(status().isMethodNotAllowed());
    }

    @Test
    @DisplayName("403: rechaza petición cuando el usuario tiene rol SERVICIO")
    void deberiaResponder403CuandoTieneRolServicio() throws Exception {
        mockMvc.perform(solicitud("123456", CUERPO).with(user("servicio").roles("SERVICIO")))
                .andExpect(status().isForbidden());

        verifyNoInteractions(descarteService);
    }

    private void esperar400(MockHttpServletRequestBuilder peticion, String mensaje) throws Exception {
        mockMvc.perform(peticion.with(csrf()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value(mensaje));
        verify(descarteService, never()).descartar(anyLong(), anyString(), anyString());
    }

    private static MockHttpServletRequestBuilder solicitud(String conflictoId, String cuerpo) {
        return patch("/api/v1/patentes/conflictos/" + conflictoId + "/descarte")
                .with(csrf())
                .contentType(MediaType.APPLICATION_JSON)
                .content(cuerpo);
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
