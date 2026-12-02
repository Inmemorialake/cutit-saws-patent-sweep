package co.edu.univalle.patentsweep.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import co.edu.univalle.patentsweep.exception.FormulaNoEncontradaException;
import co.edu.univalle.patentsweep.exception.ServicioNoDisponibleException;
import co.edu.univalle.patentsweep.integration.MaterialesClient;
import co.edu.univalle.patentsweep.model.RevisionFormula;
import co.edu.univalle.patentsweep.model.enums.OrigenRevision;
import co.edu.univalle.patentsweep.model.enums.ResultadoRevision;
import co.edu.univalle.patentsweep.repository.RevisionFormulaRepository;
import java.time.LocalDateTime;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;

@ExtendWith(MockitoExtension.class)
class HistorialConsultaServiceTest {

    private static final LocalDateTime FECHA = LocalDateTime.of(2026, 10, 15, 10, 30);

    @Mock
    private MaterialesClient materialesClient;

    @Mock
    private RevisionFormulaRepository revisionRepository;

    @InjectMocks
    private HistorialConsultaService servicio;

    @Test
    @DisplayName("consulta la página en bloques de 20 y calcula los totales")
    void deberiaConsultarLaPaginaConLosTotales() {
        // Arrange
        List<RevisionFormula> eventos = List.of(revision(1L), revision(2L));
        when(revisionRepository.findByFormulaIdOrderByFechaRevisionDescRevisionIdDesc(
                any(String.class), any(Pageable.class)))
                .thenReturn(new PageImpl<>(eventos, PageRequest.of(0, 20), 45));

        // Act
        HistorialConsultaService.PaginaHistorial resultado = servicio.consultar("form-001", 1);

        // Assert
        verify(materialesClient).verificarFormula("form-001");
        verify(revisionRepository).findByFormulaIdOrderByFechaRevisionDescRevisionIdDesc(
                "form-001", PageRequest.of(0, 20));
        assertThat(resultado.formulaId()).isEqualTo("form-001");
        assertThat(resultado.pagina()).isEqualTo(1);
        assertThat(resultado.totalPaginas()).isEqualTo(3);
        assertThat(resultado.totalEventos()).isEqualTo(45);
        assertThat(resultado.eventos()).isEqualTo(eventos);
    }

    @Test
    @DisplayName("una fórmula sin eventos devuelve cero páginas y lista vacía")
    void deberiaDevolverListaVaciaSinEventos() {
        // Arrange
        when(revisionRepository.findByFormulaIdOrderByFechaRevisionDescRevisionIdDesc(
                any(String.class), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(), PageRequest.of(0, 20), 0));

        // Act
        HistorialConsultaService.PaginaHistorial resultado = servicio.consultar("form-002", 1);

        // Assert
        assertThat(resultado.totalPaginas()).isZero();
        assertThat(resultado.totalEventos()).isZero();
        assertThat(resultado.eventos()).isEmpty();
    }

    @Test
    @DisplayName("una página posterior al total conserva los totales y devuelve lista vacía")
    void deberiaDevolverListaVaciaCuandoLaPaginaSuperaElTotal() {
        // Arrange
        when(revisionRepository.findByFormulaIdOrderByFechaRevisionDescRevisionIdDesc(
                any(String.class), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(), PageRequest.of(5, 20), 45));

        // Act
        HistorialConsultaService.PaginaHistorial resultado = servicio.consultar("form-001", 6);

        // Assert
        assertThat(resultado.pagina()).isEqualTo(6);
        assertThat(resultado.totalPaginas()).isEqualTo(3);
        assertThat(resultado.totalEventos()).isEqualTo(45);
        assertThat(resultado.eventos()).isEmpty();
    }

    @Test
    @DisplayName("si Materiales no conoce la fórmula se propaga el 404 sin consultar la base")
    void deberiaPropagarLaFormulaNoEncontrada() {
        // Arrange
        when(materialesClient.verificarFormula("form-404")).thenThrow(new FormulaNoEncontradaException());

        // Act / Assert
        assertThatThrownBy(() -> servicio.consultar("form-404", 1))
                .isInstanceOf(FormulaNoEncontradaException.class);
        verifyNoInteractions(revisionRepository);
    }

    @Test
    @DisplayName("si Materiales no responde se propaga el 503 sin consultar la base")
    void deberiaPropagarElServicioNoDisponible() {
        // Arrange
        when(materialesClient.verificarFormula("form-001"))
                .thenThrow(new ServicioNoDisponibleException("timeout"));

        // Act / Assert
        assertThatThrownBy(() -> servicio.consultar("form-001", 1))
                .isInstanceOf(ServicioNoDisponibleException.class);
        verifyNoInteractions(revisionRepository);
    }

    private static RevisionFormula revision(Long id) {
        return RevisionFormula.builder()
                .revisionId(id)
                .formulaId("form-001")
                .origen(OrigenRevision.BARRIDO_AUTOMATICO)
                .resultado(ResultadoRevision.SIN_CONFLICTO)
                .fechaRevision(FECHA)
                .build();
    }
}
