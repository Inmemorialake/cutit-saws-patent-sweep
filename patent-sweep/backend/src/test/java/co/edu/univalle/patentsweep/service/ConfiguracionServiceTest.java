package co.edu.univalle.patentsweep.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import co.edu.univalle.patentsweep.controller.dto.CriteriosBusquedaRequestDTO;
import co.edu.univalle.patentsweep.controller.dto.CriteriosBusquedaResponseDTO;
import co.edu.univalle.patentsweep.controller.dto.CriteriosVigentesResponseDTO;
import co.edu.univalle.patentsweep.controller.dto.RangoFechaRelativoDTO;
import co.edu.univalle.patentsweep.exception.ConfiguracionNoEncontradaException;
import co.edu.univalle.patentsweep.exception.CriteriosBusquedaInvalidosException;
import co.edu.univalle.patentsweep.exception.PersistenciaConfiguracionException;
import co.edu.univalle.patentsweep.model.ClasificacionPatente;
import co.edu.univalle.patentsweep.model.Configuracion;
import co.edu.univalle.patentsweep.model.Usuario;
import co.edu.univalle.patentsweep.repository.ConfiguracionRepository;
import co.edu.univalle.patentsweep.repository.UsuarioRepository;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Optional;
import java.util.stream.IntStream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataAccessResourceFailureException;

/**
 * Pruebas unitarias de {@link ConfiguracionService} para HU-01, HU-02 y HU-10.
 */
@ExtendWith(MockitoExtension.class)
class ConfiguracionServiceTest {

    private static final Instant INSTANTE_FIJO = Instant.parse("2026-11-30T19:00:00Z");
    private static final LocalDateTime FECHA_FIJA = LocalDateTime.ofInstant(INSTANTE_FIJO, ZoneOffset.UTC);

    @Mock
    private ConfiguracionRepository configuracionRepository;

    @Mock
    private CatalogoClasificacionCacheService catalogoClasificacionCacheService;

    @Mock
    private UsuarioRepository usuarioRepository;

    private ConfiguracionService servicio;

    @BeforeEach
    void preparar() {
        Clock reloj = Clock.fixed(INSTANTE_FIJO, ZoneOffset.UTC);
        servicio = new ConfiguracionService(
                configuracionRepository,
                catalogoClasificacionCacheService,
                usuarioRepository,
                reloj
        );
    }

    @Test
    @DisplayName("devuelve la configuración activa")
    void deberiaDevolverLaConfiguracionActiva() {
        Configuracion configuracion = Configuracion.builder().activa(true).build();
        when(configuracionRepository.findByActivaTrue()).thenReturn(Optional.of(configuracion));

        assertThat(servicio.criteriosVigentes()).isSameAs(configuracion);
    }

    @Test
    @DisplayName("falla si no hay configuración activa")
    void deberiaFallarSinConfiguracionActiva() {
        when(configuracionRepository.findByActivaTrue()).thenReturn(Optional.empty());

        assertThatThrownBy(() -> servicio.criteriosVigentes())
                .isInstanceOf(ConfiguracionNoEncontradaException.class);
    }

    @Test
    @DisplayName("usa un día cuando no hay frecuencia configurada")
    void deberiaUsarUnDiaPorDefecto() {
        when(configuracionRepository.findByActivaTrue()).thenReturn(Optional.empty());

        assertThat(servicio.frecuenciaVigente()).isEqualTo(Duration.ofDays(1));
    }

    @Test
    @DisplayName("interpreta la frecuencia vigente en horas, días, semanas o unidad nula")
    void deberiaLeerLaFrecuenciaVigente() {
        when(configuracionRepository.findByActivaTrue()).thenReturn(Optional.of(
                Configuracion.builder().frecuenciaValor(6).frecuenciaUnidad("HORAS").build()));
        assertThat(servicio.frecuenciaVigente()).isEqualTo(Duration.ofHours(6));

        when(configuracionRepository.findByActivaTrue()).thenReturn(Optional.of(
                Configuracion.builder().frecuenciaValor(2).frecuenciaUnidad("DIAS").build()));
        assertThat(servicio.frecuenciaVigente()).isEqualTo(Duration.ofDays(2));

        when(configuracionRepository.findByActivaTrue()).thenReturn(Optional.of(
                Configuracion.builder().frecuenciaValor(3).frecuenciaUnidad("SEMANAS").build()));
        assertThat(servicio.frecuenciaVigente()).isEqualTo(Duration.ofDays(21));

        when(configuracionRepository.findByActivaTrue()).thenReturn(Optional.of(
                Configuracion.builder().frecuenciaValor(4).frecuenciaUnidad(null).build()));
        assertThat(servicio.frecuenciaVigente()).isEqualTo(Duration.ofDays(4));
    }

    @Test
    @DisplayName("una frecuencia inválida cae a un día")
    void deberiaUsarUnDiaAnteUnaUnidadDesconocida() {
        when(configuracionRepository.findByActivaTrue()).thenReturn(Optional.of(
                Configuracion.builder().frecuenciaValor(0).frecuenciaUnidad("OTRA").build()));

        assertThat(servicio.frecuenciaVigente()).isEqualTo(Duration.ofDays(1));
    }

    @Test
    @DisplayName("actualiza criterios con clasificaciones normalizadas y rango en MESES o ANOS")
    void deberiaActualizarCriteriosConRangoEnMeses() {
        Configuracion anterior = Configuracion.builder()
                .configuracionId(1L)
                .frecuenciaValor(1)
                .frecuenciaUnidad("DIAS")
                .frecuenciaHoras(24)
                .rangoCantidad(5)
                .rangoUnidad("ANOS")
                .clasificaciones(List.of("B27B 17/00"))
                .activa(true)
                .build();
        Usuario admin = Usuario.builder().usuarioId(10L).username("admin").build();

        when(configuracionRepository.findByActivaTrue()).thenReturn(Optional.of(anterior));
        when(catalogoClasificacionCacheService.buscarPorCodigos(List.of("B24D 3/00", "B27B 17/00")))
                .thenReturn(Arrays.asList(
                        ClasificacionPatente.builder().codigo(null).build(),
                        ClasificacionPatente.builder().codigo("B27B 17/00").build(),
                        ClasificacionPatente.builder().codigo("B24D 3/00").build()
                ));
        when(usuarioRepository.findByUsername("admin")).thenReturn(Optional.of(admin));
        when(configuracionRepository.saveAndFlush(any(Configuracion.class)))
                .thenAnswer(inv -> inv.getArgument(0));

        CriteriosBusquedaRequestDTO request = new CriteriosBusquedaRequestDTO(
                List.of("  b27b 17/00 ", "b24d 3/00"),
                new RangoFechaRelativoDTO(18, "meses")
        );

        CriteriosBusquedaResponseDTO response = servicio.actualizarCriteriosBusqueda(request, "admin");

        assertThat(response.clasificaciones()).containsExactly("B27B 17/00", "B24D 3/00");
        assertThat(response.rangoFechaRelativo()).isEqualTo(new RangoFechaRelativoDTO(18, "MESES"));
        assertThat(response.fechaVigencia()).isEqualTo(FECHA_FIJA);
        assertThat(response.mensaje()).isEqualTo(ConfiguracionService.MENSAJE_EXITO);
        assertThat(anterior.isActiva()).isFalse();

        ArgumentCaptor<Configuracion> captor = ArgumentCaptor.forClass(Configuracion.class);
        verify(configuracionRepository, times(2)).saveAndFlush(captor.capture());
        Configuracion nueva = captor.getAllValues().get(1);
        assertThat(nueva.isActiva()).isTrue();
        assertThat(nueva.getUsuario()).isSameAs(admin);
        assertThat(nueva.getRangoCantidad()).isEqualTo(18);
        assertThat(nueva.getRangoUnidad()).isEqualTo("MESES");
        assertThat(nueva.getClasificaciones()).containsExactly("B27B 17/00", "B24D 3/00");
    }

    @Test
    @DisplayName("permite actualizar criterios sin rango relativo (null)")
    void deberiaPermitirRangoNulo() {
        Configuracion anterior = Configuracion.builder().activa(true).build();
        when(configuracionRepository.findByActivaTrue()).thenReturn(Optional.of(anterior));
        when(catalogoClasificacionCacheService.buscarPorCodigos(List.of("B27B 17/00")))
                .thenReturn(List.of(ClasificacionPatente.builder().codigo("B27B 17/00").build()));
        when(usuarioRepository.findByUsername(any())).thenReturn(Optional.empty());
        when(configuracionRepository.saveAndFlush(any(Configuracion.class)))
                .thenAnswer(inv -> inv.getArgument(0));

        CriteriosBusquedaResponseDTO response = servicio.actualizarCriteriosBusqueda(
                new CriteriosBusquedaRequestDTO(List.of("B27B 17/00"), null),
                "admin"
        );

        assertThat(response.rangoFechaRelativo()).isNull();
    }

    @Test
    @DisplayName("rechaza solicitud nula o clasificaciones nulas o vacías")
    void deberiaRechazarSolicitudNulaOVacia() {
        assertThatThrownBy(() -> servicio.actualizarCriteriosBusqueda(null, "admin"))
                .isInstanceOf(CriteriosBusquedaInvalidosException.class)
                .hasMessage(ConfiguracionService.MSG_CLASIFICACIONES_VACIAS);

        assertThatThrownBy(() -> servicio.actualizarCriteriosBusqueda(
                new CriteriosBusquedaRequestDTO(null, null), "admin"))
                .isInstanceOf(CriteriosBusquedaInvalidosException.class)
                .hasMessage(ConfiguracionService.MSG_CLASIFICACIONES_VACIAS);

        assertThatThrownBy(() -> servicio.actualizarCriteriosBusqueda(
                new CriteriosBusquedaRequestDTO(List.of(), null), "admin"))
                .isInstanceOf(CriteriosBusquedaInvalidosException.class)
                .hasMessage(ConfiguracionService.MSG_CLASIFICACIONES_VACIAS);

        verify(catalogoClasificacionCacheService, never()).buscarPorCodigos(anyList());
    }

    @Test
    @DisplayName("rechaza más de 20 clasificaciones")
    void deberiaRechazarMasDeVeinteClasificaciones() {
        List<String> codigos = IntStream.rangeClosed(1, 21)
                .mapToObj(i -> "A01B " + i)
                .toList();

        assertThatThrownBy(() -> servicio.actualizarCriteriosBusqueda(
                new CriteriosBusquedaRequestDTO(codigos, null), "admin"))
                .isInstanceOf(CriteriosBusquedaInvalidosException.class)
                .hasMessage(ConfiguracionService.MSG_MAX_CLASIFICACIONES);
    }

    @Test
    @DisplayName("rechaza códigos nulos, en blanco, largos o repetidos")
    void deberiaRechazarCodigosInvalidosORepetidos() {
        assertThatThrownBy(() -> servicio.actualizarCriteriosBusqueda(
                new CriteriosBusquedaRequestDTO(Collections.singletonList(null), null), "admin"))
                .isInstanceOf(CriteriosBusquedaInvalidosException.class)
                .hasMessage(ConfiguracionService.MSG_LONGITUD_O_REPETIDOS);

        assertThatThrownBy(() -> servicio.actualizarCriteriosBusqueda(
                new CriteriosBusquedaRequestDTO(List.of("   "), null), "admin"))
                .isInstanceOf(CriteriosBusquedaInvalidosException.class)
                .hasMessage(ConfiguracionService.MSG_LONGITUD_O_REPETIDOS);

        assertThatThrownBy(() -> servicio.actualizarCriteriosBusqueda(
                new CriteriosBusquedaRequestDTO(List.of("CODIGO_DEMASIADO_LARGO_123"), null), "admin"))
                .isInstanceOf(CriteriosBusquedaInvalidosException.class)
                .hasMessage(ConfiguracionService.MSG_LONGITUD_O_REPETIDOS);

        assertThatThrownBy(() -> servicio.actualizarCriteriosBusqueda(
                new CriteriosBusquedaRequestDTO(List.of("B27B 17/00", "b27b 17/00"), null), "admin"))
                .isInstanceOf(CriteriosBusquedaInvalidosException.class)
                .hasMessage(ConfiguracionService.MSG_LONGITUD_O_REPETIDOS);
    }

    @Test
    @DisplayName("rechaza clasificación no reconocida en el catálogo")
    void deberiaRechazarClasificacionNoReconocida() {
        when(catalogoClasificacionCacheService.buscarPorCodigos(List.of("X99Z 99/99")))
                .thenReturn(List.of());

        assertThatThrownBy(() -> servicio.actualizarCriteriosBusqueda(
                new CriteriosBusquedaRequestDTO(List.of("X99Z 99/99"), null), "admin"))
                .isInstanceOf(CriteriosBusquedaInvalidosException.class)
                .hasMessage(ConfiguracionService.MSG_CLASIFICACION_NO_RECONOCIDA);
    }

    @Test
    @DisplayName("rechaza rango de fechas con cantidad o unidad inválida")
    void deberiaRechazarRangoInvalido() {
        when(catalogoClasificacionCacheService.buscarPorCodigos(List.of("B27B 17/00")))
                .thenReturn(List.of(ClasificacionPatente.builder().codigo("B27B 17/00").build()));

        assertThatThrownBy(() -> servicio.actualizarCriteriosBusqueda(
                new CriteriosBusquedaRequestDTO(
                        List.of("B27B 17/00"),
                        new RangoFechaRelativoDTO(null, "MESES")
                ),
                "admin"
        ))
                .isInstanceOf(CriteriosBusquedaInvalidosException.class)
                .hasMessage(ConfiguracionService.MSG_RANGO_INVALIDO);

        assertThatThrownBy(() -> servicio.actualizarCriteriosBusqueda(
                new CriteriosBusquedaRequestDTO(
                        List.of("B27B 17/00"),
                        new RangoFechaRelativoDTO(0, "MESES")
                ),
                "admin"
        ))
                .isInstanceOf(CriteriosBusquedaInvalidosException.class)
                .hasMessage(ConfiguracionService.MSG_RANGO_INVALIDO);

        assertThatThrownBy(() -> servicio.actualizarCriteriosBusqueda(
                new CriteriosBusquedaRequestDTO(
                        List.of("B27B 17/00"),
                        new RangoFechaRelativoDTO(3, null)
                ),
                "admin"
        ))
                .isInstanceOf(CriteriosBusquedaInvalidosException.class)
                .hasMessage(ConfiguracionService.MSG_RANGO_INVALIDO);

        assertThatThrownBy(() -> servicio.actualizarCriteriosBusqueda(
                new CriteriosBusquedaRequestDTO(
                        List.of("B27B 17/00"),
                        new RangoFechaRelativoDTO(3, "  ")
                ),
                "admin"
        ))
                .isInstanceOf(CriteriosBusquedaInvalidosException.class)
                .hasMessage(ConfiguracionService.MSG_RANGO_INVALIDO);

        assertThatThrownBy(() -> servicio.actualizarCriteriosBusqueda(
                new CriteriosBusquedaRequestDTO(
                        List.of("B27B 17/00"),
                        new RangoFechaRelativoDTO(12, "DIAS")
                ),
                "admin"
        ))
                .isInstanceOf(CriteriosBusquedaInvalidosException.class)
                .hasMessage(ConfiguracionService.MSG_RANGO_INVALIDO);
    }

    @Test
    @DisplayName("envuelve fallos de acceso a datos en PersistenciaConfiguracionException")
    void deberiaLanzarPersistenciaConfiguracionExceptionAnteErrorDeBD() {
        Configuracion anterior = Configuracion.builder().activa(true).build();
        when(configuracionRepository.findByActivaTrue()).thenReturn(Optional.of(anterior));
        when(catalogoClasificacionCacheService.buscarPorCodigos(List.of("B27B 17/00")))
                .thenReturn(List.of(ClasificacionPatente.builder().codigo("B27B 17/00").build()));
        when(usuarioRepository.findByUsername("admin")).thenReturn(Optional.empty());
        when(configuracionRepository.saveAndFlush(any(Configuracion.class)))
                .thenThrow(new DataAccessResourceFailureException("fallo de conexión"));

        assertThatThrownBy(() -> servicio.actualizarCriteriosBusqueda(
                new CriteriosBusquedaRequestDTO(List.of("B27B 17/00"), new RangoFechaRelativoDTO(2, "ANOS")),
                "admin"
        ))
                .isInstanceOf(PersistenciaConfiguracionException.class)
                .hasMessage(ConfiguracionService.MSG_ERROR_PERSISTENCIA);
    }

    @Test
    @DisplayName("desactiva la configuración anterior conservando su rango en auditoría")
    void deberiaDesactivarConfiguracionAnteriorConRango() {
        Configuracion anterior = Configuracion.builder()
                .rangoCantidad(6)
                .rangoUnidad("MESES")
                .clasificaciones(List.of("B27B 17/00"))
                .activa(true)
                .build();
        when(configuracionRepository.findByActivaTrue()).thenReturn(Optional.of(anterior));
        when(catalogoClasificacionCacheService.buscarPorCodigos(List.of("B27B 17/00")))
                .thenReturn(List.of(ClasificacionPatente.builder().codigo("B27B 17/00").build()));
        when(usuarioRepository.findByUsername("admin")).thenReturn(Optional.empty());
        when(configuracionRepository.saveAndFlush(any(Configuracion.class)))
                .thenAnswer(inv -> inv.getArgument(0));

        CriteriosBusquedaResponseDTO response = servicio.actualizarCriteriosBusqueda(
                new CriteriosBusquedaRequestDTO(List.of("B27B 17/00"), null),
                "admin"
        );

        assertThat(anterior.isActiva()).isFalse();
        assertThat(response.rangoFechaRelativo()).isNull();
    }

    @Test
    @DisplayName("retorna rango nulo en auditoría si la configuración anterior tiene cantidad nula y unidad presente")
    void deberiaRetornarRangoNuloSiFaltaCantidadEnConfiguracionAnterior() {
        Configuracion anterior = Configuracion.builder()
                .rangoCantidad(null)
                .rangoUnidad("MESES")
                .clasificaciones(List.of("B27B 17/00"))
                .activa(true)
                .build();
        when(configuracionRepository.findByActivaTrue()).thenReturn(Optional.of(anterior));
        when(catalogoClasificacionCacheService.buscarPorCodigos(List.of("B27B 17/00")))
                .thenReturn(List.of(ClasificacionPatente.builder().codigo("B27B 17/00").build()));
        when(usuarioRepository.findByUsername("admin")).thenReturn(Optional.empty());
        when(configuracionRepository.saveAndFlush(any(Configuracion.class)))
                .thenAnswer(inv -> inv.getArgument(0));

        CriteriosBusquedaResponseDTO response = servicio.actualizarCriteriosBusqueda(
                new CriteriosBusquedaRequestDTO(List.of("B27B 17/00"), null),
                "admin"
        );

        assertThat(anterior.isActiva()).isFalse();
        assertThat(response.rangoFechaRelativo()).isNull();
    }

    @Test
    @DisplayName("retorna rango nulo en auditoría si la configuración anterior tiene cantidad pero unidad nula")
    void deberiaRetornarRangoNuloSiFaltaUnidadEnConfiguracionAnterior() {
        Configuracion anterior = Configuracion.builder()
                .rangoCantidad(6)
                .rangoUnidad(null)
                .clasificaciones(List.of("B27B 17/00"))
                .activa(true)
                .build();
        when(configuracionRepository.findByActivaTrue()).thenReturn(Optional.of(anterior));
        when(catalogoClasificacionCacheService.buscarPorCodigos(List.of("B27B 17/00")))
                .thenReturn(List.of(ClasificacionPatente.builder().codigo("B27B 17/00").build()));
        when(usuarioRepository.findByUsername("admin")).thenReturn(Optional.empty());
        when(configuracionRepository.saveAndFlush(any(Configuracion.class)))
                .thenAnswer(inv -> inv.getArgument(0));

        CriteriosBusquedaResponseDTO response = servicio.actualizarCriteriosBusqueda(
                new CriteriosBusquedaRequestDTO(List.of("B27B 17/00"), null),
                "admin"
        );

        assertThat(anterior.isActiva()).isFalse();
        assertThat(response.rangoFechaRelativo()).isNull();
    }

    @Test
    @DisplayName("HU-11: consulta los criterios y la frecuencia vigentes")
    void deberiaConsultarCriteriosVigentes() {
        Configuracion activa = Configuracion.builder()
                .activa(true)
                .clasificaciones(List.of("B27B 17/00", "B24D 3/00"))
                .rangoCantidad(5)
                .rangoUnidad("ANOS")
                .frecuenciaValor(12)
                .frecuenciaUnidad("HORAS")
                .vigenteDesde(FECHA_FIJA)
                .build();
        when(configuracionRepository.findByActivaTrue()).thenReturn(Optional.of(activa));

        CriteriosVigentesResponseDTO respuesta = servicio.consultarCriteriosVigentes();

        assertThat(respuesta.clasificaciones()).containsExactly("B27B 17/00", "B24D 3/00");
        assertThat(respuesta.rangoFechaRelativo()).isEqualTo(new RangoFechaRelativoDTO(5, "ANOS"));
        assertThat(respuesta.frecuencia().valorFrecuencia()).isEqualTo(12);
        assertThat(respuesta.frecuencia().unidadTiempo()).isEqualTo("HORAS");
        assertThat(respuesta.fechaVigencia()).isEqualTo(FECHA_FIJA);
        assertThat(respuesta.mensaje()).isEqualTo(ConfiguracionService.MENSAJE_CONSULTA_EXITO);
    }

    @Test
    @DisplayName("HU-11: rango nulo y lista vacía cuando la configuración no los tiene")
    void deberiaConsultarSinRangoNiClasificaciones() {
        Configuracion activa = Configuracion.builder()
                .activa(true)
                .frecuenciaValor(1)
                .frecuenciaUnidad("DIAS")
                .vigenteDesde(FECHA_FIJA)
                .build();
        when(configuracionRepository.findByActivaTrue()).thenReturn(Optional.of(activa));

        CriteriosVigentesResponseDTO respuesta = servicio.consultarCriteriosVigentes();

        assertThat(respuesta.rangoFechaRelativo()).isNull();
        assertThat(respuesta.clasificaciones()).isEmpty();
    }

    @Test
    @DisplayName("HU-11: error de lectura con el mensaje del PB")
    void deberiaFallarConMensajeDelPbSiLaLecturaFalla() {
        when(configuracionRepository.findByActivaTrue())
                .thenThrow(new DataAccessResourceFailureException("base caída"));

        assertThatThrownBy(() -> servicio.consultarCriteriosVigentes())
                .isInstanceOf(PersistenciaConfiguracionException.class)
                .hasMessage(ConfiguracionService.MSG_ERROR_CONSULTA);
    }

    @Test
    @DisplayName("HU-11: sin configuración activa responde con el mensaje del PB")
    void deberiaFallarConMensajeDelPbSinConfiguracionActiva() {
        when(configuracionRepository.findByActivaTrue()).thenReturn(Optional.empty());

        assertThatThrownBy(() -> servicio.consultarCriteriosVigentes())
                .isInstanceOf(PersistenciaConfiguracionException.class)
                .hasMessage(ConfiguracionService.MSG_ERROR_CONSULTA);
    }
}
