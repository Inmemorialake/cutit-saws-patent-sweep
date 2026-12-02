package co.edu.univalle.patentsweep.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import co.edu.univalle.patentsweep.exception.FormulaNoEncontradaException;
import co.edu.univalle.patentsweep.exception.ServicioNoDisponibleException;
import co.edu.univalle.patentsweep.integration.MaterialesClient;
import co.edu.univalle.patentsweep.model.Conflicto;
import co.edu.univalle.patentsweep.model.enums.EstadoConflicto;
import co.edu.univalle.patentsweep.repository.ConflictoRepository;
import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.CriteriaQuery;
import jakarta.persistence.criteria.Path;
import jakarta.persistence.criteria.Root;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;

/** HU-07: filtros opcionales, paginación de 20 y verificación de la fórmula en Materiales. */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class ListadoConflictosServiceTest {

    @Mock
    private ConflictoRepository conflictoRepository;
    @Mock
    private MaterialesClient materialesClient;

    @InjectMocks
    private ListadoConflictosService servicio;

    @Test
    @DisplayName("Sin filtros: no consulta Materiales y pide la página 1 de 20, de la más reciente a la más antigua")
    void deberiaListarSinFiltrosYSinVerificarLaFormula() {
        // Arrange
        Page<Conflicto> esperada = new PageImpl<>(List.of(new Conflicto()));
        when(conflictoRepository.findAll(anySpecification(), any(Pageable.class))).thenReturn(esperada);

        // Act
        Page<Conflicto> resultado = servicio.listar(null, null, 1);

        // Assert
        assertThat(resultado).isSameAs(esperada);
        verify(materialesClient, never()).verificarFormula(anyString());
        Pageable pedida = capturarPaginacion();
        assertThat(pedida.getPageNumber()).isZero();
        assertThat(pedida.getPageSize()).isEqualTo(20);
        assertThat(pedida.getSort().getOrderFor("fechaDeteccion").getDirection()).isEqualTo(Sort.Direction.DESC);
        assertThat(pedida.getSort().getOrderFor("conflictoId").getDirection()).isEqualTo(Sort.Direction.DESC);
    }

    @Test
    @DisplayName("La página n se pide como el índice n - 1")
    void deberiaConvertirLaPaginaEnIndice() {
        // Arrange
        when(conflictoRepository.findAll(anySpecification(), any(Pageable.class))).thenReturn(Page.empty());

        // Act
        servicio.listar(null, null, 3);

        // Assert
        assertThat(capturarPaginacion().getPageNumber()).isEqualTo(2);
    }

    @Test
    @DisplayName("Con formulaId verifica la fórmula en Materiales (sin reintentos) antes de consultar")
    void deberiaVerificarLaFormulaCuandoSeFiltraPorFormula() {
        // Arrange
        when(conflictoRepository.findAll(anySpecification(), any(Pageable.class))).thenReturn(Page.empty());

        // Act
        servicio.listar(null, "form-001", 1);

        // Assert
        verify(materialesClient).verificarFormula("form-001");
        verify(materialesClient, never()).obtenerFormula(anyString());
    }

    @Test
    @DisplayName("404: si la fórmula no existe en Materiales no se consulta la base de datos")
    void deberiaPropagarElNoEncontradoSinConsultarLaBase() {
        // Arrange
        when(materialesClient.verificarFormula("form-404")).thenThrow(new FormulaNoEncontradaException());

        // Act / Assert
        assertThatThrownBy(() -> servicio.listar(null, "form-404", 1))
                .isInstanceOf(FormulaNoEncontradaException.class);
        verify(conflictoRepository, never()).findAll(anySpecification(), any(Pageable.class));
    }

    @Test
    @DisplayName("503: si Materiales no responde se propaga el error sin consultar la base de datos")
    void deberiaPropagarElServicioNoDisponible() {
        // Arrange
        when(materialesClient.verificarFormula("form-001")).thenThrow(new ServicioNoDisponibleException("timeout"));

        // Act / Assert
        assertThatThrownBy(() -> servicio.listar(null, "form-001", 1))
                .isInstanceOf(ServicioNoDisponibleException.class);
        verify(conflictoRepository, never()).findAll(anySpecification(), any(Pageable.class));
    }

    @Test
    @DisplayName("El filtro compara el estado y la fórmula solo cuando se indican")
    void deberiaConstruirElFiltroSegunLosParametros() {
        // Arrange
        when(conflictoRepository.findAll(anySpecification(), any(Pageable.class))).thenReturn(Page.empty());
        CriteriaBuilder constructor = mock(CriteriaBuilder.class);
        Path<Object> ruta = rutaSimulada();

        // Act: sin filtros, solo estado, solo fórmula y ambos
        servicio.listar(null, null, 1);
        evaluar(capturarFiltro(), constructor, ruta);
        verify(constructor, never()).equal(any(), any(Object.class));

        servicio.listar(EstadoConflicto.DESCARTADO, null, 1);
        evaluar(capturarFiltro(), constructor, ruta);
        verify(constructor).equal(ruta, EstadoConflicto.DESCARTADO);
        verify(constructor, never()).equal(ruta, "form-001");

        servicio.listar(null, "form-001", 1);
        evaluar(capturarFiltro(), constructor, ruta);
        verify(constructor).equal(ruta, "form-001");

        servicio.listar(EstadoConflicto.DETECTADO, "form-001", 1);
        evaluar(capturarFiltro(), constructor, ruta);

        // Assert
        verify(constructor).equal(ruta, EstadoConflicto.DETECTADO);
    }

    private Pageable capturarPaginacion() {
        ArgumentCaptor<Pageable> captor = ArgumentCaptor.forClass(Pageable.class);
        verify(conflictoRepository).findAll(anySpecification(), captor.capture());
        return captor.getValue();
    }

    /** Captura la última especificación enviada al repositorio y reinicia el registro de llamadas. */
    private Specification<Conflicto> capturarFiltro() {
        @SuppressWarnings("unchecked")
        ArgumentCaptor<Specification<Conflicto>> captor = ArgumentCaptor.forClass(Specification.class);
        verify(conflictoRepository, atLeastOnce()).findAll(captor.capture(), any(Pageable.class));
        Specification<Conflicto> ultimo = captor.getValue();
        clearInvocations(conflictoRepository);
        return ultimo;
    }

    @SuppressWarnings("unchecked")
    private static Path<Object> rutaSimulada() {
        return mock(Path.class);
    }

    @SuppressWarnings("unchecked")
    private static void evaluar(Specification<Conflicto> filtro, CriteriaBuilder constructor, Path<Object> ruta) {
        Root<Conflicto> raiz = mock(Root.class);
        doReturn(ruta).when(raiz).get(anyString());
        filtro.toPredicate(raiz, mock(CriteriaQuery.class), constructor);
    }

    @SuppressWarnings("unchecked")
    private static Specification<Conflicto> anySpecification() {
        return any(Specification.class);
    }
}
