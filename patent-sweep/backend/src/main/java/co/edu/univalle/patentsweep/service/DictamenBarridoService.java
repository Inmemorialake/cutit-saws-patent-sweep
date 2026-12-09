package co.edu.univalle.patentsweep.service;

import co.edu.univalle.patentsweep.integration.MaterialesClient;
import co.edu.univalle.patentsweep.integration.dto.DictamenPatenteDTO;
import co.edu.univalle.patentsweep.model.Conflicto;
import co.edu.univalle.patentsweep.model.enums.EstadoConflicto;
import java.util.Comparator;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

/**
 * Avisa a Materiales/Fórmulas cuando el barrido automático encuentra conflictos en una fórmula aprobada: envía
 * el dictamen INFRACCION sin ticket y con un mensaje que indica el origen, de modo que la fórmula pase a
 * rechazada por infracción y se vuelva a revisar. Está apagado por defecto
 * ({@code patentsweep.barrido.dictamen-materiales.habilitado}) y un fallo nunca interrumpe el barrido.
 */
@Service
public class DictamenBarridoService {

    static final String RESULTADO = "INFRACCION";
    static final String ORIGEN = "BARRIDO_AUTOMATICO";
    /** Máximo de patentes por dictamen que acepta Materiales/Fórmulas. */
    static final int MAXIMO_PATENTES = 50;
    static final String MENSAJE = "Conflicto de patente detectado por barrido automático (BARRIDO_AUTOMATICO) "
            + "en una fórmula aprobada; requiere nueva revisión.";

    private static final Logger LOG = LoggerFactory.getLogger(DictamenBarridoService.class);

    private final MaterialesClient materialesClient;
    private final boolean habilitado;

    public DictamenBarridoService(MaterialesClient materialesClient,
                                  @Value("${patentsweep.barrido.dictamen-materiales.habilitado:false}")
                                  boolean habilitado) {
        this.materialesClient = materialesClient;
        this.habilitado = habilitado;
    }

    /** Devuelve true si el dictamen se envió; false si está apagado, no hay conflictos vigentes o falló. */
    public boolean notificarConflictos(String formulaId, List<Conflicto> conflictos) {
        if (!habilitado) {
            return false;
        }
        List<DictamenPatenteDTO.PatenteEnConflictoDTO> patentes = conflictos.stream()
                .filter(conflicto -> conflicto.getEstado() == EstadoConflicto.DETECTADO)
                .sorted(Comparator.comparing(conflicto -> conflicto.getPatente().getCodigoPatente()))
                .map(conflicto -> new DictamenPatenteDTO.PatenteEnConflictoDTO(
                        conflicto.getConflictoId().toString(), conflicto.getPatente().getTitulo()))
                .limit(MAXIMO_PATENTES)
                .toList();
        if (patentes.isEmpty()) {
            return false;
        }
        try {
            materialesClient.enviarDictamen(formulaId,
                    new DictamenPatenteDTO(null, RESULTADO, patentes, ORIGEN, MENSAJE),
                    new AtomicInteger()::incrementAndGet);
            LOG.info("Dictamen del barrido enviado a Materiales/Fórmulas para {} ({} conflictos)",
                    formulaId, patentes.size());
            return true;
        } catch (RuntimeException causa) {
            LOG.error("No se pudo enviar a Materiales/Fórmulas el dictamen del barrido de {}: {}",
                    formulaId, causa.getMessage());
            return false;
        }
    }
}
