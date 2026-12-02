package co.edu.univalle.patentsweep.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import co.edu.univalle.patentsweep.controller.dto.FrecuenciaBarridoRequestDTO;
import co.edu.univalle.patentsweep.controller.dto.FrecuenciaBarridoResponseDTO;
import co.edu.univalle.patentsweep.exception.ConfiguracionNoEncontradaException;
import co.edu.univalle.patentsweep.exception.FrecuenciaInvalidaException;
import co.edu.univalle.patentsweep.exception.PersistenciaConfiguracionException;
import co.edu.univalle.patentsweep.model.Configuracion;
import co.edu.univalle.patentsweep.model.Usuario;
import co.edu.univalle.patentsweep.repository.ConfiguracionRepository;
import co.edu.univalle.patentsweep.repository.UsuarioRepository;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import com.fasterxml.jackson.databind.node.NullNode;
import java.math.BigInteger;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.stream.Stream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.MethodSource;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataAccessResourceFailureException;

/** Pruebas unitarias de {@link FrecuenciaBarridoService} (HU-06). */
@ExtendWith(MockitoExtension.class)
class FrecuenciaBarridoServiceTest {

    private static final Instant INSTANTE_FIJO = Instant.parse("2026-12-02T15:30:00Z");
    private static final LocalDateTime FECHA_FIJA = LocalDateTime.ofInstant(INSTANTE_FIJO, ZoneOffset.UTC);
    private static final JsonNodeFactory NODOS = JsonNodeFactory.instance;

    @Mock
    private ConfiguracionRepository configuracionRepository;

    @Mock
    private UsuarioRepository usuarioRepository;

    private FrecuenciaBarridoService servicio;

    @BeforeEach
    void preparar() {
        servicio = new FrecuenciaBarridoService(configuracionRepository, usuarioRepository,
                Clock.fixed(INSTANTE_FIJO, ZoneOffset.UTC));
    }

    @Test
    @DisplayName("200: guarda una configuración activa nueva con la frecuencia y conserva los criterios vigentes")
    void deberiaGuardarLaFrecuenciaConservandoLosCriterios() {
        Configuracion actual = configuracionActual(List.of("B27B 17/00", "B24D 3/00"));
        Usuario admin = Usuario.builder().username("admin").build();
        when(configuracionRepository.findByActivaTrue()).thenReturn(Optional.of(actual));
        when(usuarioRepository.findByUsername("admin")).thenReturn(Optional.of(admin));

        FrecuenciaBarridoResponseDTO respuesta = servicio.actualizarFrecuencia(solicitud(12, "HORAS"), "admin");

        assertThat(respuesta.valorFrecuencia()).isEqualTo(12);
        assertThat(respuesta.unidadTiempo()).isEqualTo("HORAS");
        assertThat(respuesta.fechaActualizacion()).isEqualTo(FECHA_FIJA);
        assertThat(respuesta.mensaje()).isEqualTo("Frecuencia de barrido actualizada correctamente");

        ArgumentCaptor<Configuracion> guardadas = ArgumentCaptor.forClass(Configuracion.class);
        verify(configuracionRepository, times(2)).saveAndFlush(guardadas.capture());
        assertThat(guardadas.getAllValues().get(0)).isSameAs(actual);
        assertThat(actual.isActiva()).isFalse();

        Configuracion nueva = guardadas.getAllValues().get(1);
        assertThat(nueva.isActiva()).isTrue();
        assertThat(nueva.getFrecuenciaValor()).isEqualTo(12);
        assertThat(nueva.getFrecuenciaUnidad()).isEqualTo("HORAS");
        assertThat(nueva.getFrecuenciaHoras()).isEqualTo(12);
        assertThat(nueva.getClasificaciones()).containsExactly("B27B 17/00", "B24D 3/00");
        assertThat(nueva.getRangoCantidad()).isEqualTo(5);
        assertThat(nueva.getRangoUnidad()).isEqualTo("ANOS");
        assertThat(nueva.getUsuario()).isSameAs(admin);
        assertThat(nueva.getVigenteDesde()).isEqualTo(FECHA_FIJA);
    }

    @ParameterizedTest(name = "{0} {1} = {2} horas")
    @CsvSource({"1, HORAS, 1", "720, HORAS, 720", "1, DIAS, 24", "30, DIAS, 720", "1, SEMANAS, 168",
        "4, SEMANAS, 672", "2, dias, 48", "' 3 ', ' semanas ', 504"})
    @DisplayName("acepta los límites de cada unidad, normaliza la unidad y calcula las horas")
    void deberiaAceptarLosLimitesYCalcularLasHoras(String valor, String unidad, int horas) {
        when(configuracionRepository.findByActivaTrue()).thenReturn(Optional.of(configuracionActual(List.of())));
        when(usuarioRepository.findByUsername("admin")).thenReturn(Optional.empty());

        servicio.actualizarFrecuencia(solicitud(Integer.parseInt(valor.trim()), unidad), "admin");

        ArgumentCaptor<Configuracion> guardadas = ArgumentCaptor.forClass(Configuracion.class);
        verify(configuracionRepository, times(2)).saveAndFlush(guardadas.capture());
        Configuracion nueva = guardadas.getAllValues().get(1);
        assertThat(nueva.getFrecuenciaUnidad()).isEqualTo(unidad.trim().toUpperCase());
        assertThat(nueva.getFrecuenciaHoras()).isEqualTo(horas);
        assertThat(nueva.getUsuario()).isNull();
    }

    static Stream<Arguments> solicitudesInvalidas() {
        return Stream.of(
                Arguments.of("cuerpo ausente", null, "La frecuencia es obligatoria"),
                Arguments.of("valor ausente", new FrecuenciaBarridoRequestDTO(null, "HORAS"),
                        "La frecuencia es obligatoria"),
                Arguments.of("valor null", new FrecuenciaBarridoRequestDTO(NullNode.getInstance(), "HORAS"),
                        "La frecuencia es obligatoria"),
                Arguments.of("decimal", new FrecuenciaBarridoRequestDTO(NODOS.numberNode(12.5), "HORAS"),
                        "La frecuencia debe ser un número entero positivo"),
                Arguments.of("texto", new FrecuenciaBarridoRequestDTO(NODOS.textNode("12"), "HORAS"),
                        "La frecuencia debe ser un número entero positivo"),
                Arguments.of("cero", solicitud(0, "HORAS"), "La frecuencia debe ser un número entero positivo"),
                Arguments.of("negativo", solicitud(-3, "DIAS"), "La frecuencia debe ser un número entero positivo"),
                Arguments.of("unidad ausente", solicitud(12, null), "La unidad de tiempo es obligatoria"),
                Arguments.of("unidad en blanco", solicitud(12, "  "), "La unidad de tiempo es obligatoria"),
                Arguments.of("unidad desconocida", solicitud(12, "MINUTOS"),
                        "La unidad de tiempo debe ser HORAS, DIAS o SEMANAS"),
                Arguments.of("721 horas", solicitud(721, "HORAS"),
                        "La frecuencia ingresada no es válida. Debe estar entre 1 hora y 30 días"),
                Arguments.of("31 días", solicitud(31, "DIAS"),
                        "La frecuencia ingresada no es válida. Debe estar entre 1 hora y 30 días"),
                Arguments.of("5 semanas", solicitud(5, "SEMANAS"),
                        "La frecuencia ingresada no es válida. Debe estar entre 1 hora y 30 días"),
                Arguments.of("entero enorme", new FrecuenciaBarridoRequestDTO(
                                NODOS.numberNode(new BigInteger("99999999999999999999")), "HORAS"),
                        "La frecuencia ingresada no es válida. Debe estar entre 1 hora y 30 días"));
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("solicitudesInvalidas")
    @DisplayName("400: rechaza la solicitud con el mensaje del PB y sin tocar la base")
    void deberiaRechazarSolicitudesInvalidas(String caso, FrecuenciaBarridoRequestDTO solicitud, String mensaje) {
        assertThatThrownBy(() -> servicio.actualizarFrecuencia(solicitud, "admin"))
                .isInstanceOf(FrecuenciaInvalidaException.class)
                .hasMessage(mensaje);

        verifyNoInteractions(configuracionRepository, usuarioRepository);
    }

    @Test
    @DisplayName("usa una lista vacía si la configuración vigente no tiene clasificaciones")
    void deberiaTolerarClasificacionesNulas() {
        when(configuracionRepository.findByActivaTrue()).thenReturn(Optional.of(configuracionActual(null)));

        servicio.actualizarFrecuencia(solicitud(2, "DIAS"), null);

        ArgumentCaptor<Configuracion> guardadas = ArgumentCaptor.forClass(Configuracion.class);
        verify(configuracionRepository, times(2)).saveAndFlush(guardadas.capture());
        assertThat(guardadas.getAllValues().get(1).getClasificaciones()).isEmpty();
    }

    @Test
    @DisplayName("falla si no hay configuración activa")
    void deberiaFallarSinConfiguracionActiva() {
        when(configuracionRepository.findByActivaTrue()).thenReturn(Optional.empty());

        assertThatThrownBy(() -> servicio.actualizarFrecuencia(solicitud(1, "DIAS"), "admin"))
                .isInstanceOf(ConfiguracionNoEncontradaException.class);
    }

    @Test
    @DisplayName("500: convierte un fallo de la base en el mensaje del PB")
    void deberiaTraducirElFalloDePersistencia() {
        when(configuracionRepository.findByActivaTrue()).thenReturn(Optional.of(configuracionActual(List.of())));
        when(configuracionRepository.saveAndFlush(any())).thenThrow(new DataAccessResourceFailureException("caída"));

        assertThatThrownBy(() -> servicio.actualizarFrecuencia(solicitud(6, "HORAS"), "admin"))
                .isInstanceOf(PersistenciaConfiguracionException.class)
                .hasMessage("No fue posible guardar la configuración de frecuencia")
                .hasCauseInstanceOf(DataAccessResourceFailureException.class);
    }

    private static FrecuenciaBarridoRequestDTO solicitud(int valor, String unidad) {
        JsonNode nodo = NODOS.numberNode(valor);
        return new FrecuenciaBarridoRequestDTO(nodo, unidad);
    }

    private static Configuracion configuracionActual(List<String> clasificaciones) {
        return Configuracion.builder()
                .frecuenciaValor(1)
                .frecuenciaUnidad("DIAS")
                .frecuenciaHoras(24)
                .rangoCantidad(5)
                .rangoUnidad("ANOS")
                .clasificaciones(clasificaciones)
                .activa(true)
                .vigenteDesde(FECHA_FIJA.minusDays(3))
                .build();
    }
}
