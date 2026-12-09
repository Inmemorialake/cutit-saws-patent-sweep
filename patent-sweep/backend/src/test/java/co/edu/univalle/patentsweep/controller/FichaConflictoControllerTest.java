package co.edu.univalle.patentsweep.controller;

import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;

import co.edu.univalle.patentsweep.config.JacksonConfig;
import co.edu.univalle.patentsweep.controller.mapper.ConflictoMapper;
import co.edu.univalle.patentsweep.exception.ConflictoNoEncontradoException;
import co.edu.univalle.patentsweep.exception.FichaConflictoExceptionHandler;
import co.edu.univalle.patentsweep.exception.GlobalExceptionHandler;
import co.edu.univalle.patentsweep.model.Conflicto;
import co.edu.univalle.patentsweep.model.Patente;
import co.edu.univalle.patentsweep.model.Usuario;
import co.edu.univalle.patentsweep.model.enums.EstadoConflicto;
import co.edu.univalle.patentsweep.model.enums.EstadoVigenciaPatente;
import co.edu.univalle.patentsweep.service.FichaConflictoService;
import java.time.LocalDate;
import java.time.LocalDateTime;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.context.annotation.Bean;
import org.springframework.http.HttpStatus;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

/** Criterios de aceptación de HU-08 vistos desde el contrato REST: códigos HTTP, formatos y mensajes exactos. */
@WebMvcTest(FichaConflictoController.class)
@Import({FichaConflictoControllerTest.ConfiguracionSeguridadTest.class, GlobalExceptionHandler.class,
        FichaConflictoExceptionHandler.class, JacksonConfig.class, ConflictoMapper.class})
@WithMockUser(username = "supervisor", roles = "ADMINISTRADOR")
class FichaConflictoControllerTest {

    private static final String RUTA = "/api/v1/patentes/conflictos/";

    @Autowired
    private WebApplicationContext context;

    private MockMvc mockMvc;

    @MockitoBean
    private FichaConflictoService fichaService;

    @BeforeEach
    void prepararMockMvc() {
        this.mockMvc = MockMvcBuilders.webAppContextSetup(context)
                .apply(springSecurity())
                .build();
    }

    @Test
    @DisplayName("200: ficha de un conflicto DETECTADO con fechas del PB y descarte en null")
    void deberiaResponder200ConConflictoDetectado() throws Exception {
        when(fichaService.consultar(123456L)).thenReturn(conflicto(EstadoConflicto.DETECTADO));

        mockMvc.perform(get(RUTA + "123456"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.conflictoId").value("123456"))
                .andExpect(jsonPath("$.formulaId").value("form-001"))
                .andExpect(jsonPath("$.patenteId").value("PAT-998822"))
                .andExpect(jsonPath("$.tituloPatente").value("Aleación para cadenas de corte"))
                .andExpect(jsonPath("$.tipoProducto").value("Aleación metálica"))
                .andExpect(jsonPath("$.estadoPatente").value("CONCEDIDA"))
                .andExpect(jsonPath("$.estadoConflicto").value("DETECTADO"))
                .andExpect(jsonPath("$.fechaDeteccion").value("15/10/2026 10:30:00"))
                .andExpect(jsonPath("$.fechaSolicitud").value("10/03/2018"))
                .andExpect(jsonPath("$.fechaConcesion").value("22/06/2020"))
                .andExpect(jsonPath("$.fechaVencimiento").value("10/03/2038"))
                .andExpect(jsonPath("$.jurisdiccion").value("US"))
                .andExpect(jsonPath("$.resumen").value("Aleación a base de hierro con cobalto y níquel"))
                .andExpect(jsonPath("$.reivindicaciones[0]").value("1. Una aleación que comprende hierro"))
                .andExpect(jsonPath("$.reivindicaciones[1]").value("2. La aleación de la reivindicación 1"))
                .andExpect(jsonPath("$.motivoDescarte").isEmpty())
                .andExpect(jsonPath("$.usuarioDescarte").isEmpty())
                .andExpect(jsonPath("$.fechaDescarte").isEmpty())
                .andExpect(jsonPath("$.mensaje").value("Detalle de la patente obtenido correctamente"));
    }

    @Test
    @DisplayName("200: un conflicto DESCARTADO trae los datos del descarte")
    void deberiaResponder200ConDatosDelDescarte() throws Exception {
        when(fichaService.consultar(123456L)).thenReturn(conflicto(EstadoConflicto.DESCARTADO));

        mockMvc.perform(get(RUTA + "123456"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.estadoConflicto").value("DESCARTADO"))
                .andExpect(jsonPath("$.motivoDescarte").value("La patente protege otra aleación"))
                .andExpect(jsonPath("$.usuarioDescarte").value("jperez"))
                .andExpect(jsonPath("$.fechaDescarte").value("16/10/2026 09:00:00"));
    }

    @Test
    @DisplayName("400: conflictoId con menos de 6 dígitos")
    void deberiaResponder400ConIdCorto() throws Exception {
        esperar400("12345");
    }

    @Test
    @DisplayName("400: conflictoId no numérico")
    void deberiaResponder400ConIdNoNumerico() throws Exception {
        esperar400("abc123");
    }

    @Test
    @DisplayName("400: conflictoId con más de 6 dígitos")
    void deberiaResponder400ConIdLargo() throws Exception {
        esperar400("1234567");
    }

    @Test
    @DisplayName("404: el conflicto no existe")
    void deberiaResponder404() throws Exception {
        when(fichaService.consultar(999999L)).thenThrow(new ConflictoNoEncontradoException());

        mockMvc.perform(get(RUTA + "999999"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.detail").value("El conflicto consultado no fue encontrado"));
    }

    @Test
    @DisplayName("500: un fallo de la base responde el mensaje del PB sin detalles técnicos")
    void deberiaResponder500() throws Exception {
        when(fichaService.consultar(123456L)).thenThrow(new DataAccessResourceFailureException("conexión caída"));

        mockMvc.perform(get(RUTA + "123456"))
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.detail")
                        .value("No fue posible obtener el detalle de la patente. Intente nuevamente"));
    }

    @Test
    @DisplayName("405: otro método HTTP sobre la ruta de la ficha")
    void deberiaResponder405ConOtroMetodo() throws Exception {
        mockMvc.perform(delete(RUTA + "123456").with(csrf()))
                .andExpect(status().isMethodNotAllowed());
    }

    @Test
    @DisplayName("403: rechaza petición cuando el usuario tiene rol SERVICIO")
    void deberiaResponder403CuandoTieneRolServicio() throws Exception {
        mockMvc.perform(get(RUTA + "123456").with(user("servicio").roles("SERVICIO")))
                .andExpect(status().isForbidden());

        verifyNoInteractions(fichaService);
    }

    private void esperar400(String conflictoId) throws Exception {
        mockMvc.perform(get(RUTA + conflictoId))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("El identificador del conflicto no es válido"));
        verify(fichaService, never()).consultar(anyLong());
    }

    private static Conflicto conflicto(EstadoConflicto estado) {
        Patente patente = Patente.builder().codigoPatente("PAT-998822").titulo("Aleación para cadenas de corte")
                .tipoProducto("Aleación metálica").estadoVigencia(EstadoVigenciaPatente.CONCEDIDA)
                .fechaSolicitud(LocalDate.of(2018, 3, 10)).fechaConcesion(LocalDate.of(2020, 6, 22))
                .fechaVencimiento(LocalDate.of(2038, 3, 10)).jurisdiccion("US")
                .resumen("Aleación a base de hierro con cobalto y níquel")
                .reivindicaciones("1. Una aleación que comprende hierro\n2. La aleación de la reivindicación 1")
                .build();
        Conflicto.ConflictoBuilder builder = Conflicto.builder().conflictoId(123456L).formulaId("form-001")
                .patente(patente).estado(estado).fechaDeteccion(LocalDateTime.of(2026, 10, 15, 10, 30));
        if (estado == EstadoConflicto.DESCARTADO) {
            builder.motivoDescarte("La patente protege otra aleación")
                    .usuarioDescarte(Usuario.builder().username("jperez").build())
                    .fechaDescarte(LocalDateTime.of(2026, 10, 16, 9, 0));
        }
        return builder.build();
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
