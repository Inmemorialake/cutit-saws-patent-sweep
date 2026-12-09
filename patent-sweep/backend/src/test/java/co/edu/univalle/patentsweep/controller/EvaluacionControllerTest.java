package co.edu.univalle.patentsweep.controller;

import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;

import co.edu.univalle.patentsweep.config.JacksonConfig;
import co.edu.univalle.patentsweep.exception.EvaluacionDuplicadaException;
import co.edu.univalle.patentsweep.exception.EvaluacionNoRecibidaException;
import co.edu.univalle.patentsweep.exception.GlobalExceptionHandler;
import co.edu.univalle.patentsweep.service.EvaluacionService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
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

@WebMvcTest(EvaluacionController.class)
@Import({EvaluacionControllerTest.ConfiguracionSeguridadTest.class, GlobalExceptionHandler.class, JacksonConfig.class})
@WithMockUser(username = "materiales", roles = "SERVICIO")
class EvaluacionControllerTest {

    private static final String RUTA = "/api/v1/patentes/evaluar-formula";
    private static final String MENSAJE_FORMULA =
            "El código de la fórmula es obligatorio y debe tener el formato form-NNN";
    private static final String MENSAJE_TICKET =
            "El ticketEvaluacionId es obligatorio y debe tener el formato tck-NNN";

    @Autowired
    private WebApplicationContext context;

    private MockMvc mockMvc;

    @MockitoBean
    private EvaluacionService evaluacionService;

    @BeforeEach
    void prepararMockMvc() {
        this.mockMvc = MockMvcBuilders.webAppContextSetup(context)
                .apply(springSecurity())
                .build();
    }

    @Test
    @DisplayName("202: acepta la solicitud y devuelve el cuerpo del PB")
    void deberiaResponder202ConElCuerpoDelPB() throws Exception {
        mockMvc.perform(solicitud("{\"formulaId\":\"form-001\",\"ticketEvaluacionId\":\"tck-001\"}"))
                .andExpect(status().isAccepted())
                .andExpect(jsonPath("$.formulaId").value("form-001"))
                .andExpect(jsonPath("$.ticketEvaluacionId").value("tck-001"))
                .andExpect(jsonPath("$.mensaje").value("Evaluación recibida y en proceso"));

        verify(evaluacionService).recibir("form-001", "tck-001");
    }

    @Test
    @DisplayName("400: formulaId con formato inválido")
    void deberiaResponder400ConFormulaInvalida() throws Exception {
        mockMvc.perform(solicitud("{\"formulaId\":\"FORM-1\",\"ticketEvaluacionId\":\"tck-001\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value(MENSAJE_FORMULA));
    }

    @Test
    @DisplayName("400: ticketEvaluacionId con formato inválido")
    void deberiaResponder400ConTicketInvalido() throws Exception {
        mockMvc.perform(solicitud("{\"formulaId\":\"form-001\",\"ticketEvaluacionId\":\"ticket-1\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value(MENSAJE_TICKET));
    }

    @Test
    @DisplayName("400: ticketEvaluacionId ausente")
    void deberiaResponder400SinTicket() throws Exception {
        mockMvc.perform(solicitud("{\"formulaId\":\"form-001\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value(MENSAJE_TICKET));
    }

    @Test
    @DisplayName("400: cuerpo ilegible")
    void deberiaResponder400ConCuerpoIlegible() throws Exception {
        mockMvc.perform(solicitud("no es json"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("El cuerpo de la petición no es válido"));
    }


    @Test
    @DisplayName("409: el ticket ya fue recibido")
    void deberiaResponder409ConTicketDuplicado() throws Exception {
        when(evaluacionService.recibir("form-001", "tck-001")).thenThrow(new EvaluacionDuplicadaException());

        mockMvc.perform(solicitud("{\"formulaId\":\"form-001\",\"ticketEvaluacionId\":\"tck-001\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("La evaluación para este ticket ya fue recibida"));
    }

    @Test
    @DisplayName("500: no fue posible registrar la solicitud")
    void deberiaResponder500SiFallaElRegistro() throws Exception {
        when(evaluacionService.recibir("form-001", "tck-001"))
                .thenThrow(new EvaluacionNoRecibidaException(new RuntimeException("base caída")));

        mockMvc.perform(solicitud("{\"formulaId\":\"form-001\",\"ticketEvaluacionId\":\"tck-001\"}"))
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.detail").value("No fue posible recibir la solicitud de evaluación"));
    }

    @Test
    @DisplayName("403: rechaza petición cuando el usuario no tiene rol SERVICIO ni ADMINISTRADOR")
    void deberiaResponder403CuandoNoTieneRolPermitido() throws Exception {
        mockMvc.perform(solicitud("{\"formulaId\":\"form-001\",\"ticketEvaluacionId\":\"tck-001\"}")
                        .with(user("usuario_sin_rol").roles("OTRO")))
                .andExpect(status().isForbidden());

        verifyNoInteractions(evaluacionService);
    }

    private static MockHttpServletRequestBuilder solicitud(String cuerpo) {
        return post(RUTA)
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
