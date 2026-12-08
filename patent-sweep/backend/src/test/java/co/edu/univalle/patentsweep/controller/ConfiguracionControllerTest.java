package co.edu.univalle.patentsweep.controller;

import static org.assertj.core.api.AssertionsForClassTypes.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.anonymous;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import co.edu.univalle.patentsweep.config.JacksonConfig;
import co.edu.univalle.patentsweep.controller.dto.CriteriosBusquedaRequestDTO;
import co.edu.univalle.patentsweep.controller.dto.CriteriosBusquedaResponseDTO;
import co.edu.univalle.patentsweep.controller.dto.CriteriosVigentesResponseDTO;
import co.edu.univalle.patentsweep.controller.dto.FrecuenciaVigenteDTO;
import co.edu.univalle.patentsweep.controller.dto.RangoFechaRelativoDTO;
import co.edu.univalle.patentsweep.exception.CriteriosBusquedaInvalidosException;
import co.edu.univalle.patentsweep.exception.GlobalExceptionHandler;
import co.edu.univalle.patentsweep.exception.PersistenciaConfiguracionException;
import co.edu.univalle.patentsweep.service.ConfiguracionService;
import java.time.LocalDateTime;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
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

@WebMvcTest(ConfiguracionController.class)
@Import({ConfiguracionControllerTest.ConfiguracionSeguridadTest.class, GlobalExceptionHandler.class, JacksonConfig.class})
@WithMockUser(username = "admin_univalle", roles = "ADMINISTRADOR")
class ConfiguracionControllerTest {

    private static final String RUTA = "/api/v1/patentes/configuracion/criterios-busqueda";
    private static final LocalDateTime FECHA_VIGENCIA = LocalDateTime.of(2026, 11, 30, 21, 0);
    private static final String MENSAJE_EXITO =
            "Configuración de criterios de búsqueda actualizada correctamente";
    private static final String MSG_CLASIFICACIONES_VACIAS =
            "Debe especificarse al menos una clasificación de patente";
    private static final String MSG_ERROR_PERSISTENCIA =
            "No fue posible guardar la configuración de criterios de búsqueda";

    private static final String MENSAJE_CONSULTA = "Criterios de búsqueda vigentes obtenidos correctamente";
    private static final String MSG_ERROR_CONSULTA = "No fue posible obtener el estado de los criterios de búsqueda";

    @Autowired
    private WebApplicationContext context;

    private MockMvc mockMvc;

    @MockitoBean
    private ConfiguracionService configuracionService;

    @BeforeEach
    void prepararMockMvc() {
        this.mockMvc = MockMvcBuilders.webAppContextSetup(context)
                .apply(springSecurity())
                .build();
    }

    @Test
    @DisplayName("200: actualiza clasificaciones y rango relativo y devuelve criterios vigentes")
    void deberiaResponder200AlActualizarCriteriosConRango() throws Exception {
        CriteriosBusquedaResponseDTO respuesta = new CriteriosBusquedaResponseDTO(
                List.of("B27B 17/00", "B24D 3/00"),
                new RangoFechaRelativoDTO(6, "MESES"),
                FECHA_VIGENCIA,
                MENSAJE_EXITO
        );
        when(configuracionService.actualizarCriteriosBusqueda(any(CriteriosBusquedaRequestDTO.class), eq("admin_univalle")))
                .thenReturn(respuesta);

        String cuerpo = """
                {
                  "clasificaciones": ["B27B 17/00", "B24D 3/00"],
                  "rangoFechaRelativo": { "cantidad": 6, "unidad": "MESES" }
                }
                """;

        mockMvc.perform(solicitud(cuerpo))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.clasificaciones[0]").value("B27B 17/00"))
                .andExpect(jsonPath("$.clasificaciones[1]").value("B24D 3/00"))
                .andExpect(jsonPath("$.rangoFechaRelativo.cantidad").value(6))
                .andExpect(jsonPath("$.rangoFechaRelativo.unidad").value("MESES"))
                .andExpect(jsonPath("$.mensaje").value(MENSAJE_EXITO));

        verify(configuracionService).actualizarCriteriosBusqueda(any(CriteriosBusquedaRequestDTO.class), eq("admin_univalle"));
    }

    @Test
    @DisplayName("200: permite actualizar criterios sin rango de fecha relativo")
    void deberiaResponder200SinRangoFechaRelativo() throws Exception {
        CriteriosBusquedaResponseDTO respuesta = new CriteriosBusquedaResponseDTO(
                List.of("B27B 17/00"),
                null,
                FECHA_VIGENCIA,
                MENSAJE_EXITO
        );
        when(configuracionService.actualizarCriteriosBusqueda(any(CriteriosBusquedaRequestDTO.class), eq("admin_univalle")))
                .thenReturn(respuesta);

        mockMvc.perform(solicitud("{\"clasificaciones\":[\"B27B 17/00\"]}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.clasificaciones[0]").value("B27B 17/00"))
                .andExpect(jsonPath("$.rangoFechaRelativo").doesNotExist())
                .andExpect(jsonPath("$.mensaje").value(MENSAJE_EXITO));
    }

    @Test
    @DisplayName("400: criterios o rango de fechas inválidos")
    void deberiaResponder400ConCriteriosInvalidos() throws Exception {
        when(configuracionService.actualizarCriteriosBusqueda(any(), eq("admin_univalle")))
                .thenThrow(new CriteriosBusquedaInvalidosException(MSG_CLASIFICACIONES_VACIAS));

        mockMvc.perform(solicitud("{\"clasificaciones\":[]}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value(MSG_CLASIFICACIONES_VACIAS));
    }

    @Test
    @DisplayName("400: cuerpo ausente o ilegible")
    void deberiaResponder400ConCuerpoIlegible() throws Exception {
        mockMvc.perform(solicitud("no es json"))
                .andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("401: rechaza petición cuando el usuario no está autenticado")
    void deberiaResponder401CuandoNoEstaAutenticado() throws Exception {
        mockMvc.perform(solicitud("{\"clasificaciones\":[\"B27B 17/00\"]}").with(anonymous()))
                .andExpect(status().isUnauthorized());

        verifyNoInteractions(configuracionService);
    }

    @Test
    @DisplayName("403: rechaza petición cuando el usuario no tiene rol ADMINISTRADOR")
    void deberiaResponder403CuandoNoTieneRolAdministrador() throws Exception {
        mockMvc.perform(solicitud("{\"clasificaciones\":[\"B27B 17/00\"]}")
                        .with(user("analista_univalle").roles("USUARIO")))
                .andExpect(status().isForbidden());

        verifyNoInteractions(configuracionService);
    }

    @Test
    @DisplayName("500: error interno al persistir la configuración")
    void deberiaResponder500CuandoFallaLaPersistencia() throws Exception {
        when(configuracionService.actualizarCriteriosBusqueda(any(), eq("admin_univalle")))
                .thenThrow(new PersistenciaConfiguracionException(MSG_ERROR_PERSISTENCIA, new RuntimeException("fallo de persistencia")));

        mockMvc.perform(solicitud("{\"clasificaciones\":[\"B27B 17/00\"]}"))
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.detail").value(MSG_ERROR_PERSISTENCIA));
    }

    @Test
    @DisplayName("pasa usuarioSesion nulo cuando Authentication es null en invocación directa")
    void deberiaPasarUsuarioNuloCuandoAuthenticationEsNull() {
        ConfiguracionController controladorDirecto = new ConfiguracionController(configuracionService);
        CriteriosBusquedaRequestDTO request = new CriteriosBusquedaRequestDTO(List.of("B27B 17/00"), null);
        CriteriosBusquedaResponseDTO respuesta = new CriteriosBusquedaResponseDTO(
                List.of("B27B 17/00"), null, FECHA_VIGENCIA, MENSAJE_EXITO);
        when(configuracionService.actualizarCriteriosBusqueda(request, null)).thenReturn(respuesta);

        ResponseEntity<CriteriosBusquedaResponseDTO> resultado =
                controladorDirecto.actualizarCriteriosBusqueda(request, null);

        assertThat(resultado.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(resultado.getBody()).isSameAs(respuesta);
        verify(configuracionService).actualizarCriteriosBusqueda(request, null);
    }

    @Test
    @DisplayName("HU-11 200: devuelve criterios, rango, frecuencia y fecha de vigencia")
    void deberiaConsultarLosCriteriosVigentes() throws Exception {
        when(configuracionService.consultarCriteriosVigentes()).thenReturn(new CriteriosVigentesResponseDTO(
                List.of("B27B 17/00", "B24D 3/00"),
                new RangoFechaRelativoDTO(5, "ANOS"),
                new FrecuenciaVigenteDTO(12, "HORAS"),
                FECHA_VIGENCIA,
                MENSAJE_CONSULTA));

        mockMvc.perform(get(RUTA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.clasificaciones[1]").value("B24D 3/00"))
                .andExpect(jsonPath("$.rangoFechaRelativo.cantidad").value(5))
                .andExpect(jsonPath("$.rangoFechaRelativo.unidad").value("ANOS"))
                .andExpect(jsonPath("$.frecuencia.valorFrecuencia").value(12))
                .andExpect(jsonPath("$.frecuencia.unidadTiempo").value("HORAS"))
                .andExpect(jsonPath("$.fechaVigencia").value("30/11/2026 21:00:00"))
                .andExpect(jsonPath("$.mensaje").value(MENSAJE_CONSULTA));
    }

    @Test
    @DisplayName("HU-11 200: el rango es nulo cuando no hay límite por fecha")
    void deberiaConsultarSinRangoDeFecha() throws Exception {
        when(configuracionService.consultarCriteriosVigentes()).thenReturn(new CriteriosVigentesResponseDTO(
                List.of("B27B 17/00"), null, new FrecuenciaVigenteDTO(1, "DIAS"), FECHA_VIGENCIA,
                MENSAJE_CONSULTA));

        mockMvc.perform(get(RUTA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.rangoFechaRelativo").value(org.hamcrest.Matchers.nullValue()))
                .andExpect(jsonPath("$.frecuencia.unidadTiempo").value("DIAS"));
    }

    @Test
    @DisplayName("HU-11 401: sin autenticación")
    void deberiaResponder401AlConsultarSinAutenticar() throws Exception {
        mockMvc.perform(get(RUTA).with(anonymous()))
                .andExpect(status().isUnauthorized());

        verifyNoInteractions(configuracionService);
    }

    @Test
    @DisplayName("HU-11 403: solo el rol ADMINISTRADOR consulta los criterios")
    void deberiaResponder403AlConsultarSinRolAdministrador() throws Exception {
        mockMvc.perform(get(RUTA).with(user("servicio").roles("SERVICIO")))
                .andExpect(status().isForbidden());

        verifyNoInteractions(configuracionService);
    }

    @Test
    @DisplayName("HU-11 500: falla la lectura de la configuración")
    void deberiaResponder500CuandoFallaLaConsulta() throws Exception {
        when(configuracionService.consultarCriteriosVigentes())
                .thenThrow(new PersistenciaConfiguracionException(MSG_ERROR_CONSULTA, new RuntimeException("base caída")));

        mockMvc.perform(get(RUTA))
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.detail").value(MSG_ERROR_CONSULTA));
    }

    private static MockHttpServletRequestBuilder solicitud(String cuerpo) {
        return put(RUTA)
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
