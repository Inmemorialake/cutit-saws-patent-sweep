package co.edu.univalle.patentsweep.controller.mapper;

import static org.assertj.core.api.Assertions.assertThat;

import co.edu.univalle.patentsweep.controller.dto.EventoHistorialDTO;
import co.edu.univalle.patentsweep.model.RevisionFormula;
import co.edu.univalle.patentsweep.model.Usuario;
import co.edu.univalle.patentsweep.model.enums.OrigenRevision;
import co.edu.univalle.patentsweep.model.enums.ResultadoRevision;
import java.time.LocalDateTime;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class HistorialMapperTest {

    private static final LocalDateTime FECHA = LocalDateTime.of(2026, 10, 15, 10, 30);

    private final HistorialMapper mapper = new HistorialMapper();

    @Test
    @DisplayName("Una búsqueda manual muestra el usuario que ejecutó la revisión")
    void deberiaMostrarElUsuarioDeLaBusquedaManual() {
        // Arrange
        RevisionFormula revision = revision(OrigenRevision.BUSQUEDA_MANUAL,
                Usuario.builder().username("ingeniera").build());

        // Act
        EventoHistorialDTO evento = mapper.aEvento(revision);

        // Assert
        assertThat(evento.fechaEvento()).isEqualTo(FECHA);
        assertThat(evento.tipoOrigen()).isEqualTo(OrigenRevision.BUSQUEDA_MANUAL);
        assertThat(evento.resultado()).isEqualTo(ResultadoRevision.CON_CONFLICTO);
        assertThat(evento.usuarioResponsable()).isEqualTo("ingeniera");
    }

    @Test
    @DisplayName("Una búsqueda manual sin usuario en la base se muestra como SISTEMA")
    void deberiaUsarSistemaCuandoLaBusquedaManualNoTieneUsuario() {
        // Act
        EventoHistorialDTO evento = mapper.aEvento(revision(OrigenRevision.BUSQUEDA_MANUAL, null));

        // Assert
        assertThat(evento.usuarioResponsable()).isEqualTo("SISTEMA");
    }

    @Test
    @DisplayName("Los orígenes automáticos siempre se muestran como SISTEMA")
    void deberiaMostrarSistemaEnLosOrigenesAutomaticos() {
        // Act
        EventoHistorialDTO barrido = mapper.aEvento(revision(OrigenRevision.BARRIDO_AUTOMATICO,
                Usuario.builder().username("ingeniera").build()));
        EventoHistorialDTO evaluacion = mapper.aEvento(revision(OrigenRevision.EVALUACION_AUTOMATICA, null));

        // Assert
        assertThat(barrido.usuarioResponsable()).isEqualTo("SISTEMA");
        assertThat(evaluacion.usuarioResponsable()).isEqualTo("SISTEMA");
    }

    private static RevisionFormula revision(OrigenRevision origen, Usuario usuario) {
        return RevisionFormula.builder()
                .formulaId("form-001")
                .origen(origen)
                .resultado(ResultadoRevision.CON_CONFLICTO)
                .fechaRevision(FECHA)
                .usuario(usuario)
                .build();
    }
}
