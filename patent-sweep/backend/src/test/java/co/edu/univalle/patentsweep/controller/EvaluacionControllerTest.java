package co.edu.univalle.patentsweep.controller;

import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import co.edu.univalle.patentsweep.config.JacksonConfig;
import co.edu.univalle.patentsweep.exception.GlobalExceptionHandler;
import co.edu.univalle.patentsweep.service.EvaluacionService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

@WebMvcTest(EvaluacionController.class)
@AutoConfigureMockMvc(addFilters = false)
@Import({GlobalExceptionHandler.class, JacksonConfig.class})
@WithMockUser(username = "materiales", roles = "SERVICIO")
class EvaluacionControllerTest {

    private static final String RUTA = "/api/v1/patentes/evaluar-formula";
    private static final String MENSAJE_FORMULA =
            "El código de la fórmula es obligatorio y debe tener el formato form-NNN";
    private static final String MENSAJE_TICKET =
            "El ticketEvaluacionId es obligatorio y debe tener el formato tck-NNN";

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private EvaluacionService evaluacionService;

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

    private static MockHttpServletRequestBuilder solicitud(String cuerpo) {
        return post(RUTA).contentType(MediaType.APPLICATION_JSON).content(cuerpo);
    }

}
