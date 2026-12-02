package co.edu.univalle.patentsweep.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.task.TaskRejectedException;

import co.edu.univalle.patentsweep.exception.EvaluacionDuplicadaException;
import co.edu.univalle.patentsweep.exception.EvaluacionNoRecibidaException;
import co.edu.univalle.patentsweep.model.EvaluacionFormula;
import co.edu.univalle.patentsweep.model.enums.EstadoEvaluacion;
import co.edu.univalle.patentsweep.repository.EvaluacionFormulaRepository;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.UUID;
import org.slf4j.MDC;
import org.springframework.dao.DataAccessException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;

/** Recibe y orquesta la evaluación automática de fórmulas (HU-03). */
@Service 
public class EvaluacionService {

    private static final Logger LOG = LoggerFactory.getLogger(EvaluacionService.class);

    private final EvaluacionFormulaRepository evaluacionRepository;
    private final EvaluacionProcesador procesador;
    private final Clock reloj;

    public EvaluacionService(EvaluacionFormulaRepository evaluacionRepository, EvaluacionProcesador procesador,
                             Clock reloj) {
        this.evaluacionRepository = evaluacionRepository;
        this.procesador = procesador;
        this.reloj = reloj;
    }

    /**
     * Registra la solicitud en EN_PROCESO (PB HU-03, criterio 2) y lanza la evaluación en segundo plano
     * sin esperarla, así que responde muy por debajo de los 5 s.
     */
    public EvaluacionFormula recibir(String formulaId, String ticketEvaluacionId) {
        EvaluacionFormula evaluacion = registrar(formulaId, ticketEvaluacionId);
        try {
            procesador.procesar(evaluacion.getEvaluacionId(), MDC.get("traceId"));
        } catch (TaskRejectedException e) {
            // La cola está llena: la solicitud no se aceptó. Se retira para que Materiales pueda reintentar
            // con el mismo ticket sin recibir 409 por una evaluación que nadie va a procesar.
            retirar(evaluacion);
            throw new EvaluacionNoRecibidaException(e);
        }
        return evaluacion;
    }

    
    private EvaluacionFormula registrar(String formulaId, String ticketEvaluacionId) {
        try {
            if (evaluacionRepository.existsByTicket(ticketEvaluacionId)) {
                throw new EvaluacionDuplicadaException();
            }
            return evaluacionRepository.saveAndFlush(EvaluacionFormula.builder()
                    .evaluacionId(UUID.randomUUID())
                    .formulaId(formulaId)
                    .ticket(ticketEvaluacionId)
                    .estado(EstadoEvaluacion.EN_PROCESO)
                    .fechaSolicitud(LocalDateTime.now(reloj))
                    .build());
        } catch (DataIntegrityViolationException e) {
            // Dos peticiones con el mismo ticket pasaron la verificación a la vez: gana la que inserta primero.
            if (evaluacionRepository.existsByTicket(ticketEvaluacionId)) {
                throw new EvaluacionDuplicadaException();
            }
            throw new EvaluacionNoRecibidaException(e);
        } catch (DataAccessException e) {
            throw new EvaluacionNoRecibidaException(e);
        }
    }

    private void retirar(EvaluacionFormula evaluacion) {
        try {
            evaluacionRepository.deleteById(evaluacion.getEvaluacionId());
        } catch (DataAccessException e) {
            LOG.error("No se pudo retirar la evaluación {} que no entró a la cola: {}",
                    evaluacion.getTicket(), e.getMessage());
        }
    }


}
