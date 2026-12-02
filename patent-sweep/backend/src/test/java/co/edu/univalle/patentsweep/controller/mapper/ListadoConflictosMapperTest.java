package co.edu.univalle.patentsweep.controller.mapper;

import static org.assertj.core.api.Assertions.assertThat;

import co.edu.univalle.patentsweep.controller.dto.ConflictoListadoDTO;
import co.edu.univalle.patentsweep.controller.dto.ListadoConflictosResponseDTO;
import co.edu.univalle.patentsweep.model.Conflicto;
import co.edu.univalle.patentsweep.model.Patente;
import co.edu.univalle.patentsweep.model.enums.EstadoConflicto;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;

/** HU-07: traducción de una página de conflictos al contrato del listado. */
class ListadoConflictosMapperTest {

    private static final LocalDateTime FECHA = LocalDateTime.of(2026, 10, 15, 10, 30, 0);

    private final ConflictoMapper mapper = new ConflictoMapper();

    @Test
    @DisplayName("La fila lleva el id de 6 dígitos, la fórmula, el código de patente, el título cortado a 60 y el estado")
    void deberiaArmarLaFilaDelListado() {
        // Arrange
        Conflicto conflicto = conflicto(100007L, "T".repeat(80), EstadoConflicto.DESCARTADO);

        // Act
        ConflictoListadoDTO fila = mapper.aFilaDeListado(conflicto, Map.of("form-002", "3"));

        // Assert
        assertThat(fila.conflictoId()).isEqualTo("100007");
        assertThat(fila.formulaId()).isEqualTo("form-002");
        assertThat(fila.versionFormula()).isEqualTo("3");
        assertThat(fila.esUltimaVersion()).isTrue();
        assertThat(mapper.aFilaDeListado(conflicto, Map.of("form-002", "4")).esUltimaVersion()).isFalse();
        assertThat(mapper.aFilaDeListado(conflicto, Map.of()).esUltimaVersion()).isFalse();
        assertThat(fila.patenteId()).isEqualTo("PAT-998822");
        assertThat(fila.tituloPatente()).hasSize(60);
        assertThat(fila.estadoConflicto()).isEqualTo(EstadoConflicto.DESCARTADO);
        assertThat(fila.fechaDeteccion()).isEqualTo(FECHA);
    }

    @Test
    @DisplayName("La respuesta lleva la página pedida, el total de páginas, el total de conflictos y el mensaje de éxito")
    void deberiaArmarLaRespuestaConResultados() {
        // Arrange
        var pagina = new PageImpl<>(List.of(conflicto(100001L, "Título", EstadoConflicto.DETECTADO)),
                PageRequest.of(0, 20), 27);

        // Act
        ListadoConflictosResponseDTO respuesta = mapper.aRespuestaDeListado(pagina, 1, Map.of());

        // Assert
        assertThat(respuesta.pagina()).isEqualTo(1);
        assertThat(respuesta.totalPaginas()).isEqualTo(2);
        assertThat(respuesta.totalConflictos()).isEqualTo(27);
        assertThat(respuesta.conflictos()).hasSize(1);
        assertThat(respuesta.mensaje()).isEqualTo("Listado de conflictos obtenido correctamente");
    }

    @Test
    @DisplayName("Una página vacía lleva el mensaje del PB y conserva los totales")
    void deberiaArmarLaRespuestaVacia() {
        // Arrange
        var pagina = new PageImpl<Conflicto>(List.of(), PageRequest.of(4, 20), 27);

        // Act
        ListadoConflictosResponseDTO respuesta = mapper.aRespuestaDeListado(pagina, 5, Map.of());

        // Assert
        assertThat(respuesta.conflictos()).isEmpty();
        assertThat(respuesta.totalConflictos()).isEqualTo(27);
        assertThat(respuesta.mensaje()).isEqualTo("No se encontraron conflictos con los filtros aplicados");
    }

    private static Conflicto conflicto(Long id, String titulo, EstadoConflicto estado) {
        Patente patente = Patente.builder().codigoPatente("PAT-998822").titulo(titulo).build();
        return Conflicto.builder().conflictoId(id).formulaId("form-002").versionFormula("3").patente(patente).estado(estado)
                .fechaDeteccion(FECHA).build();
    }
}
