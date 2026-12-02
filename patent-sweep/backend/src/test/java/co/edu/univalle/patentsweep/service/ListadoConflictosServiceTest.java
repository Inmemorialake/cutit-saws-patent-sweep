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
import co.edu.univalle.patentsweep.model.RevisionFormula;
import co.edu.univalle.patentsweep.model.enums.EstadoConflicto;
import co.edu.univalle.patentsweep.repository.ConflictoRepository;
import co.edu.univalle.patentsweep.repository.RevisionFormulaRepository;
import co.edu.univalle.patentsweep.service.ListadoConflictosService.CampoOrden;
import co.edu.univalle.patentsweep.service.ListadoConflictosService.Orden;
import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.CriteriaQuery;
import jakarta.persistence.criteria.Path;
import jakarta.persistence.criteria.Root;
import java.util.List;
import java.util.Map;
import java.util.Optional;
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
    @Mock
    private RevisionFormulaRepository revisionRepository;

    @InjectMocks
    private ListadoConflictosService servicio;

    @Test
    @DisplayName("Sin filtros: no consulta Materiales y pide la página 1 de 20, de la más reciente a la más antigua")
    void deberiaListarSinFiltrosYSinVerificarLaFormula() {
        // Arrange
        Page<Conflicto> esperada = new PageImpl<>(List.of(new Conflicto()));
        when(conflictoRepository.findAll(anySpecification(), any(Pageable.class))).thenReturn(esperada);

        // Act
        Page<Conflicto> resultado = servicio.listar(null, null, 1, Orden.PREDETERMINADO);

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
        servicio.listar(null, null, 3, Orden.PREDETERMINADO);

        // Assert
        assertThat(capturarPaginacion().getPageNumber()).isEqualTo(2);
    }

    @Test
    @DisplayName("Con formulaId verifica la fórmula en Materiales (sin reintentos) antes de consultar")
    void deberiaVerificarLaFormulaCuandoSeFiltraPorFormula() {
        // Arrange
        when(conflictoRepository.findAll(anySpecification(), any(Pageable.class))).thenReturn(Page.empty());

        // Act
        servicio.listar(null, "form-001", 1, Orden.PREDETERMINADO);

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
        assertThatThrownBy(() -> servicio.listar(null, "form-404", 1, Orden.PREDETERMINADO))
                .isInstanceOf(FormulaNoEncontradaException.class);
        verify(conflictoRepository, never()).findAll(anySpecification(), any(Pageable.class));
    }

    @Test
    @DisplayName("503: si Materiales no responde se propaga el error sin consultar la base de datos")
    void deberiaPropagarElServicioNoDisponible() {
        // Arrange
        when(materialesClient.verificarFormula("form-001")).thenThrow(new ServicioNoDisponibleException("timeout"));

        // Act / Assert
        assertThatThrownBy(() -> servicio.listar(null, "form-001", 1, Orden.PREDETERMINADO))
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
        servicio.listar(null, null, 1, Orden.PREDETERMINADO);
        evaluar(capturarFiltro(), constructor, ruta);
        verify(constructor, never()).equal(any(), any(Object.class));

        servicio.listar(EstadoConflicto.DESCARTADO, null, 1, Orden.PREDETERMINADO);
        evaluar(capturarFiltro(), constructor, ruta);
        verify(constructor).equal(ruta, EstadoConflicto.DESCARTADO);
        verify(constructor, never()).equal(ruta, "form-001");

        servicio.listar(null, "form-001", 1, Orden.PREDETERMINADO);
        evaluar(capturarFiltro(), constructor, ruta);
        verify(constructor).equal(ruta, "form-001");

        servicio.listar(EstadoConflicto.DETECTADO, "form-001", 1, Orden.PREDETERMINADO);
        evaluar(capturarFiltro(), constructor, ruta);

        // Assert
        verify(constructor).equal(ruta, EstadoConflicto.DETECTADO);
    }

    @Test
    @DisplayName("Ordena por id o por fecha en el sentido pedido; por versión lo hace la especificación")
    void deberiaOrdenarSegunLaColumnaPedida() {
        when(conflictoRepository.findAll(anySpecification(), any(Pageable.class))).thenReturn(Page.empty());

        servicio.listar(null, null, 1, new Orden(CampoOrden.CONFLICTO_ID, true));
        assertThat(capturarPaginacion().getSort()).isEqualTo(Sort.by(Sort.Direction.ASC, "conflictoId"));
        clearInvocations(conflictoRepository);

        servicio.listar(null, null, 1, new Orden(CampoOrden.FECHA_DETECCION, true));
        assertThat(capturarPaginacion().getSort().getOrderFor("fechaDeteccion").isAscending()).isTrue();
        clearInvocations(conflictoRepository);

        servicio.listar(null, null, 1, new Orden(CampoOrden.VERSION, false));
        assertThat(capturarPaginacion().getSort().isUnsorted()).isTrue();
    }

    @Test
    @DisplayName("El orden por versión se aplica a la consulta de filas, no a la de conteo, en ambos sentidos")
    void deberiaOrdenarPorVersionSoloLasFilas() {
        when(conflictoRepository.findAll(anySpecification(), any(Pageable.class))).thenReturn(Page.empty());
        for (boolean ascendente : new boolean[] {true, false}) {
            servicio.listar(null, null, 1, new Orden(CampoOrden.VERSION, ascendente));
            Specification<Conflicto> filtro = capturarFiltro();

            CriteriaQuery<?> filas = consultaDe(Conflicto.class);
            evaluarConsulta(filtro, filas);
            verify(filas).orderBy(any(), any(), any());

            for (Class<?> tipoConteo : List.of(Long.class, long.class)) {
                CriteriaQuery<?> conteo = consultaDe(tipoConteo);
                evaluarConsulta(filtro, conteo);
                verify(conteo, never()).orderBy(any(), any(), any());
            }
        }
    }

    @Test
    @DisplayName("La última versión de cada fórmula sale de su revisión más reciente; sin versión, no figura")
    void deberiaObtenerLasUltimasVersiones() {
        when(revisionRepository.findFirstByFormulaIdOrderByFechaRevisionDescRevisionIdDesc("form-001"))
                .thenReturn(Optional.of(RevisionFormula.builder().versionFormula("3").build()));
        when(revisionRepository.findFirstByFormulaIdOrderByFechaRevisionDescRevisionIdDesc("form-002"))
                .thenReturn(Optional.of(new RevisionFormula()));
        List<Conflicto> conflictos = List.of(Conflicto.builder().formulaId("form-001").build(),
                Conflicto.builder().formulaId("form-001").build(),
                Conflicto.builder().formulaId("form-002").build());

        Map<String, String> versiones = servicio.ultimasVersiones(conflictos);

        assertThat(versiones).containsExactly(Map.entry("form-001", "3"));
        verify(revisionRepository).findFirstByFormulaIdOrderByFechaRevisionDescRevisionIdDesc("form-001");
    }

    @SuppressWarnings("unchecked")
    private static CriteriaQuery<Object> consultaDe(Class<?> tipo) {
        CriteriaQuery<Object> consulta = mock(CriteriaQuery.class);
        doReturn(tipo).when(consulta).getResultType();
        return consulta;
    }

    @SuppressWarnings("unchecked")
    private static void evaluarConsulta(Specification<Conflicto> filtro, CriteriaQuery<?> consulta) {
        Root<Conflicto> raiz = mock(Root.class);
        doReturn(mock(Path.class)).when(raiz).get(anyString());
        filtro.toPredicate(raiz, consulta, mock(CriteriaBuilder.class));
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
