package co.edu.univalle.patentsweep.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import co.edu.univalle.patentsweep.exception.ConflictoNoEncontradoException;
import co.edu.univalle.patentsweep.exception.ConflictoYaDescartadoException;
import co.edu.univalle.patentsweep.model.Conflicto;
import co.edu.univalle.patentsweep.model.Usuario;
import co.edu.univalle.patentsweep.model.enums.EstadoConflicto;
import co.edu.univalle.patentsweep.repository.ConflictoRepository;
import co.edu.univalle.patentsweep.repository.UsuarioRepository;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class DescarteServiceTest {

    private static final Clock RELOJ = Clock.fixed(Instant.parse("2026-10-15T10:30:00.123Z"), ZoneOffset.UTC);
    private static final String MOTIVO = "La patente protege una aleación con titanio, que la fórmula no usa.";

    @Mock
    private ConflictoRepository conflictoRepository;
    @Mock
    private UsuarioRepository usuarioRepository;

    private DescarteService servicio;

    @BeforeEach
    void preparar() {
        servicio = new DescarteService(conflictoRepository, usuarioRepository, RELOJ);
    }

    @Test
    @DisplayName("descarta un conflicto DETECTADO y guarda motivo, usuario y fecha sin milisegundos")
    void deberiaDescartarConflictoDetectado() {
        Conflicto conflicto = Conflicto.builder().conflictoId(123456L).estado(EstadoConflicto.DETECTADO).build();
        Usuario usuario = Usuario.builder().username("jperez").build();
        when(conflictoRepository.buscarParaDescartar(123456L)).thenReturn(Optional.of(conflicto));
        when(usuarioRepository.findByUsername("jperez")).thenReturn(Optional.of(usuario));
        when(conflictoRepository.saveAndFlush(conflicto)).thenReturn(conflicto);

        Conflicto resultado = servicio.descartar(123456L, MOTIVO, "jperez");

        assertThat(resultado.getEstado()).isEqualTo(EstadoConflicto.DESCARTADO);
        assertThat(resultado.getMotivoDescarte()).isEqualTo(MOTIVO);
        assertThat(resultado.getUsuarioDescarte()).isSameAs(usuario);
        assertThat(resultado.getFechaDescarte()).isEqualTo(LocalDateTime.of(2026, 10, 15, 10, 30, 0));
    }

    @Test
    @DisplayName("404: el conflicto no existe")
    void deberiaFallarSiElConflictoNoExiste() {
        when(conflictoRepository.buscarParaDescartar(999999L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> servicio.descartar(999999L, MOTIVO, "jperez"))
                .isInstanceOf(ConflictoNoEncontradoException.class)
                .hasMessage("El conflicto consultado no fue encontrado");
        verify(conflictoRepository, never()).saveAndFlush(any());
    }

    @Test
    @DisplayName("409: un conflicto DESCARTADO no se vuelve a descartar ni cambia sus datos")
    void deberiaFallarSiYaEstabaDescartado() {
        LocalDateTime fechaOriginal = LocalDateTime.of(2026, 10, 1, 8, 0);
        Conflicto conflicto = Conflicto.builder().conflictoId(123456L).estado(EstadoConflicto.DESCARTADO)
                .motivoDescarte("Motivo original del descarte").fechaDescarte(fechaOriginal).build();
        when(conflictoRepository.buscarParaDescartar(123456L)).thenReturn(Optional.of(conflicto));

        assertThatThrownBy(() -> servicio.descartar(123456L, MOTIVO, "jperez"))
                .isInstanceOf(ConflictoYaDescartadoException.class)
                .hasMessage("El conflicto ya fue descartado previamente");
        assertThat(conflicto.getMotivoDescarte()).isEqualTo("Motivo original del descarte");
        assertThat(conflicto.getFechaDescarte()).isEqualTo(fechaOriginal);
        verify(conflictoRepository, never()).saveAndFlush(any());
    }

    @Test
    @DisplayName("falla sin guardar si el usuario del token no existe en la base")
    void deberiaFallarSiElUsuarioNoExiste() {
        Conflicto conflicto = Conflicto.builder().conflictoId(123456L).estado(EstadoConflicto.DETECTADO).build();
        when(conflictoRepository.buscarParaDescartar(123456L)).thenReturn(Optional.of(conflicto));
        when(usuarioRepository.findByUsername("fantasma")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> servicio.descartar(123456L, MOTIVO, "fantasma"))
                .isInstanceOf(IllegalStateException.class);
        assertThat(conflicto.getEstado()).isEqualTo(EstadoConflicto.DETECTADO);
        verify(conflictoRepository, never()).saveAndFlush(any());
    }
}
