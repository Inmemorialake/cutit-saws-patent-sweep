package co.edu.univalle.patentsweep.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

import co.edu.univalle.patentsweep.exception.ServicioNoDisponibleException;
import co.edu.univalle.patentsweep.integration.MaterialesClient;
import co.edu.univalle.patentsweep.integration.dto.DictamenPatenteDTO;
import co.edu.univalle.patentsweep.model.Conflicto;
import co.edu.univalle.patentsweep.model.Patente;
import co.edu.univalle.patentsweep.model.enums.EstadoConflicto;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class DictamenBarridoServiceTest {

    @Mock
    private MaterialesClient materialesClient;

    @Test
    @DisplayName("no envía nada cuando está apagado")
    void noDeberiaEnviarSiEstaApagado() {
        boolean enviado = new DictamenBarridoService(materialesClient, false)
                .notificarConflictos("form-001", List.of(conflicto(1L, "PAT-1", EstadoConflicto.DETECTADO)));

        assertThat(enviado).isFalse();
        verifyNoInteractions(materialesClient);
    }

    @Test
    @DisplayName("envía INFRACCION sin ticket y con el mensaje del barrido, solo con los conflictos detectados")
    void deberiaEnviarElDictamenDelBarrido() {
        List<Conflicto> conflictos = List.of(
                conflicto(2L, "PAT-2", EstadoConflicto.DETECTADO),
                conflicto(3L, "PAT-3", EstadoConflicto.DESCARTADO),
                conflicto(1L, "PAT-1", EstadoConflicto.DETECTADO));

        boolean enviado = new DictamenBarridoService(materialesClient, true)
                .notificarConflictos("form-001", conflictos);

        assertThat(enviado).isTrue();
        ArgumentCaptor<DictamenPatenteDTO> captor = ArgumentCaptor.forClass(DictamenPatenteDTO.class);
        verify(materialesClient).enviarDictamen(eq("form-001"), captor.capture(), any());
        DictamenPatenteDTO dictamen = captor.getValue();
        assertThat(dictamen.ticketEvaluacionId()).isNull();
        assertThat(dictamen.resultado()).isEqualTo("INFRACCION");
        assertThat(dictamen.origen()).isEqualTo("BARRIDO_AUTOMATICO");
        assertThat(dictamen.mensaje()).contains("barrido automático");
        assertThat(dictamen.patentesEnConflicto()).extracting(DictamenPatenteDTO.PatenteEnConflictoDTO::conflictoId)
                .containsExactly("000001", "000002");
    }

    @Test
    @DisplayName("ajusta al contrato de Materiales: título de 60 caracteres y no más de 50 patentes")
    void deberiaAjustarseAlContratoDeMateriales() {
        List<Conflicto> conflictos = new java.util.ArrayList<>();
        conflictos.add(conflictoConTitulo(1L, "PAT-000", "x".repeat(75)));
        for (long i = 2; i <= 60; i++) {
            conflictos.add(conflicto(i, String.format("PAT-%03d", i), EstadoConflicto.DETECTADO));
        }

        new DictamenBarridoService(materialesClient, true).notificarConflictos("form-001", conflictos);

        ArgumentCaptor<DictamenPatenteDTO> captor = ArgumentCaptor.forClass(DictamenPatenteDTO.class);
        verify(materialesClient).enviarDictamen(eq("form-001"), captor.capture(), any());
        assertThat(captor.getValue().patentesEnConflicto()).hasSize(50);
        assertThat(captor.getValue().patentesEnConflicto().get(0).titulo()).hasSize(60);
    }

    @Test
    @DisplayName("no envía si todos los conflictos están descartados")
    void noDeberiaEnviarSinConflictosVigentes() {
        boolean enviado = new DictamenBarridoService(materialesClient, true)
                .notificarConflictos("form-001", List.of(conflicto(1L, "PAT-1", EstadoConflicto.DESCARTADO)));

        assertThat(enviado).isFalse();
        verifyNoInteractions(materialesClient);
    }

    @Test
    @DisplayName("un fallo de Materiales no se propaga")
    void noDeberiaPropagarFallosDeMateriales() {
        doThrow(new ServicioNoDisponibleException("timeout")).when(materialesClient)
                .enviarDictamen(eq("form-001"), any(), any());

        boolean enviado = new DictamenBarridoService(materialesClient, true)
                .notificarConflictos("form-001", List.of(conflicto(1L, "PAT-1", EstadoConflicto.DETECTADO)));

        assertThat(enviado).isFalse();
    }

    private static Conflicto conflictoConTitulo(Long id, String codigoPatente, String titulo) {
        return Conflicto.builder()
                .conflictoId(id)
                .formulaId("form-001")
                .estado(EstadoConflicto.DETECTADO)
                .patente(Patente.builder().codigoPatente(codigoPatente).titulo(titulo).build())
                .build();
    }

    private static Conflicto conflicto(Long id, String codigoPatente, EstadoConflicto estado) {
        return Conflicto.builder()
                .conflictoId(id)
                .formulaId("form-001")
                .estado(estado)
                .patente(Patente.builder().codigoPatente(codigoPatente).titulo("Título " + codigoPatente).build())
                .build();
    }
}
