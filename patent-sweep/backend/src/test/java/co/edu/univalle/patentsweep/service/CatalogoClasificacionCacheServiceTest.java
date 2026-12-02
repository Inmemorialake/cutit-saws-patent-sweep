package co.edu.univalle.patentsweep.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import co.edu.univalle.patentsweep.model.ClasificacionPatente;
import co.edu.univalle.patentsweep.repository.ClasificacionPatenteRepository;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

/**
 * Pruebas unitarias de {@link CatalogoClasificacionCacheService}.
 */
@ExtendWith(MockitoExtension.class)
class CatalogoClasificacionCacheServiceTest {

    @Mock
    private ClasificacionPatenteRepository repository;

    private CatalogoClasificacionCacheService servicio;

    @BeforeEach
    void preparar() {
        servicio = new CatalogoClasificacionCacheService(repository);
    }

    @Test
    @DisplayName("normaliza, deduplica y ordena los códigos antes de consultar el repositorio")
    void deberiaNormalizarYConsultarRepositorio() {
        ClasificacionPatente c1 = ClasificacionPatente.builder().codigo("B24D 3/00").build();
        ClasificacionPatente c2 = ClasificacionPatente.builder().codigo("B27B 17/00").build();
        when(repository.findByCodigoIn(List.of("B24D 3/00", "B27B 17/00"))).thenReturn(List.of(c1, c2));

        List<ClasificacionPatente> resultado = servicio.buscarPorCodigos(
                List.of("  b27b 17/00 ", "B24D 3/00", "b27b 17/00")
        );

        assertThat(resultado).containsExactly(c1, c2);
        verify(repository).findByCodigoIn(List.of("B24D 3/00", "B27B 17/00"));
    }
}
