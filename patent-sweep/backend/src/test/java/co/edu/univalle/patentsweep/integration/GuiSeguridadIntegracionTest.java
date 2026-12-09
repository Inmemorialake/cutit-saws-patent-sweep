package co.edu.univalle.patentsweep.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Clock;
import java.time.ZoneId;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.MockMvc;

/** Auditoría del frontend: CSP solo en la GUI, favicon público y reloj en hora de Colombia (ADR-013). */
class GuiSeguridadIntegracionTest extends IntegracionBase {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private Clock reloj;

    @Test
    @DisplayName("la página de la GUI envía una Content-Security-Policy estricta")
    void deberiaEnviarCspEnLaGui() throws Exception {
        String politica = mockMvc.perform(get("/index.html"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getHeader("Content-Security-Policy");

        assertThat(politica).contains("default-src 'self'", "script-src 'self'", "style-src 'self'",
                "object-src 'none'", "frame-ancestors 'none'");
    }

    @Test
    @DisplayName("Swagger UI no recibe la política de la GUI, porque usa estilos en línea")
    void noDeberiaAplicarCspASwagger() throws Exception {
        mockMvc.perform(get("/swagger-ui/index.html"))
                .andExpect(header().doesNotExist("Content-Security-Policy"));
    }

    @Test
    @DisplayName("el favicon, el script del tema y la fuente son públicos")
    void deberiaServirLosRecursosDeLaGuiSinToken() throws Exception {
        mockMvc.perform(get("/favicon.svg")).andExpect(status().isOk());
        mockMvc.perform(get("/tema.js")).andExpect(status().isOk());
        mockMvc.perform(get("/fuentes/atkinson-hyperlegible-next-latin.woff2")).andExpect(status().isOk());
    }

    @Test
    @DisplayName("el reloj de la aplicación está en hora de Colombia")
    void deberiaUsarHoraDeColombia() {
        assertThat(reloj.getZone()).isEqualTo(ZoneId.of("America/Bogota"));
    }
}
