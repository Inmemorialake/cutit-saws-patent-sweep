package co.edu.univalle.patentsweep.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

import co.edu.univalle.patentsweep.exception.ConflictoNoEncontradoException;
import co.edu.univalle.patentsweep.model.Conflicto;
import co.edu.univalle.patentsweep.repository.ConflictoRepository;
import java.util.Optional;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class FichaConflictoServiceTest {

    @Mock
    private ConflictoRepository conflictoRepository;

    @InjectMocks
    private FichaConflictoService servicio;

    @Test
    @DisplayName("devuelve el conflicto guardado en la base de Patent Sweep")
    void deberiaDevolverElConflicto() {
        Conflicto conflicto = Conflicto.builder().conflictoId(123456L).build();
        when(conflictoRepository.findFichaByConflictoId(123456L)).thenReturn(Optional.of(conflicto));

        assertThat(servicio.consultar(123456L)).isSameAs(conflicto);
    }

    @Test
    @DisplayName("404: el conflicto no existe")
    void deberiaFallarSiNoExiste() {
        when(conflictoRepository.findFichaByConflictoId(999999L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> servicio.consultar(999999L))
                .isInstanceOf(ConflictoNoEncontradoException.class)
                .hasMessage("El conflicto consultado no fue encontrado");
    }
}
