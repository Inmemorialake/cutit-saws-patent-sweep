package co.edu.univalle.patentsweep.integration;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import co.edu.univalle.patentsweep.model.enums.Rol;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

/** HU-08 de punta a punta: la ficha se lee de la base de Patent Sweep, no de la fuente externa (PB 3.8). */
class FichaConflictoIntegracionTest extends IntegracionBase {

    @Autowired
    private MockMvc mockMvc;

    private String conflictoId;

    /**
     * Una búsqueda manual de form-001 registra PAT-108001. El código es exclusivo de esta clase porque la tabla
     * patente no se limpia entre pruebas y otra clase podría haberla guardado sin reivindicaciones.
     */
    @BeforeEach
    void crearConflicto() throws Exception {
        materialesResponde("form-001", 200, formulaJson("form-001", "APROBADA"));
        fuenteResponde(200, "[" + patenteJson("PAT-108001", "Aleación de hierro, cobalto y níquel",
                "Cadenas de corte").replace("\"reivindicaciones\":[]",
                "\"reivindicaciones\":[\"1. Una aleación de hierro\",\"2. Con cobalto\"]") + "]");
        mockMvc.perform(post(RUTA).header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenAdministrador())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"formulaId\":\"form-001\"}"))
                .andExpect(status().isOk());
        conflictoId = String.format("%06d", jdbc.queryForObject(
                "SELECT conflicto_id FROM conflicto WHERE formula_id = 'form-001'", Long.class));
        // A partir de aquí la fuente externa falla: la ficha no debe consultarla.
        fuenteResponde(500, "{}");
    }

    @Test
    @DisplayName("200: un usuario SERVICIO ve la ficha guardada, con reivindicaciones y sin datos de descarte")
    void deberiaMostrarLaFicha() throws Exception {
        consultar(conflictoId, jwtProvider.generarToken(USUARIO, Rol.SERVICIO))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.conflictoId").value(conflictoId))
                .andExpect(jsonPath("$.formulaId").value("form-001"))
                .andExpect(jsonPath("$.versionFormula").value("1"))
                .andExpect(jsonPath("$.patenteId").value("PAT-108001"))
                .andExpect(jsonPath("$.tituloPatente").value("Aleación de hierro, cobalto y níquel"))
                .andExpect(jsonPath("$.estadoPatente").value("CONCEDIDA"))
                .andExpect(jsonPath("$.estadoConflicto").value("DETECTADO"))
                .andExpect(jsonPath("$.fechaSolicitud").value("15/03/2025"))
                .andExpect(jsonPath("$.fechaVencimiento").value("15/03/2045"))
                .andExpect(jsonPath("$.reivindicaciones.length()").value(2))
                .andExpect(jsonPath("$.reivindicaciones[1]").value("2. Con cobalto"))
                .andExpect(jsonPath("$.formulaEvaluada.nombre").value("Aleación Cuchilla Diamante A"))
                .andExpect(jsonPath("$.formulaEvaluada.aplicacionTecnica")
                        .value("Cadena de corte para motosierra Ripit 5000"))
                .andExpect(jsonPath("$.formulaEvaluada.componentes.length()").value(4))
                .andExpect(jsonPath("$.formulaEvaluada.componentes[0].nombreMaterial").value("Hierro"))
                .andExpect(jsonPath("$.formulaEvaluada.componentes[0].porcentaje").value(60.0))
                .andExpect(jsonPath("$.motivoDescarte").isEmpty())
                .andExpect(jsonPath("$.usuarioDescarte").isEmpty());
    }

    @Test
    @DisplayName("200: tras el descarte (HU-09) la ficha muestra motivo, usuario y fecha")
    void deberiaMostrarLosDatosDelDescarte() throws Exception {
        mockMvc.perform(patch("/api/v1/patentes/conflictos/" + conflictoId + "/descarte")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenAdministrador())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"motivoDescarte\":\"La patente protege una aleación con titanio\"}"))
                .andExpect(status().isOk());

        consultar(conflictoId, tokenAdministrador())
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.estadoConflicto").value("DESCARTADO"))
                .andExpect(jsonPath("$.motivoDescarte").value("La patente protege una aleación con titanio"))
                .andExpect(jsonPath("$.usuarioDescarte").value(USUARIO))
                .andExpect(jsonPath("$.fechaDescarte").isNotEmpty());
    }

    @Test
    @DisplayName("404: el conflicto no existe")
    void deberiaResponder404() throws Exception {
        consultar("999999", tokenAdministrador())
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.detail").value("El conflicto consultado no fue encontrado"));
    }

    @Test
    @DisplayName("401: sin token no se ve la ficha")
    void deberiaResponder401SinToken() throws Exception {
        mockMvc.perform(get("/api/v1/patentes/conflictos/" + conflictoId))
                .andExpect(status().isUnauthorized());
    }

    private ResultActions consultar(String id, String token) throws Exception {
        return mockMvc.perform(get("/api/v1/patentes/conflictos/" + id)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token));
    }
}
