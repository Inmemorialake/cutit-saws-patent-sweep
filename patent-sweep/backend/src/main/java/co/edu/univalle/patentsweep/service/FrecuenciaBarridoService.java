package co.edu.univalle.patentsweep.service;

import co.edu.univalle.patentsweep.controller.dto.FrecuenciaBarridoRequestDTO;
import co.edu.univalle.patentsweep.controller.dto.FrecuenciaBarridoResponseDTO;
import co.edu.univalle.patentsweep.exception.ConfiguracionNoEncontradaException;
import co.edu.univalle.patentsweep.exception.FrecuenciaInvalidaException;
import co.edu.univalle.patentsweep.exception.PersistenciaConfiguracionException;
import co.edu.univalle.patentsweep.model.Configuracion;
import co.edu.univalle.patentsweep.model.Usuario;
import co.edu.univalle.patentsweep.repository.ConfiguracionRepository;
import co.edu.univalle.patentsweep.repository.UsuarioRepository;
import com.fasterxml.jackson.databind.JsonNode;
import java.math.BigInteger;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import lombok.extern.slf4j.Slf4j;
import org.slf4j.MDC;
import org.springframework.dao.DataAccessException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Cambia la frecuencia del barrido automático (HU-06). Igual que HU-10, guarda una configuración activa nueva y deja
 * la anterior inactiva como registro de auditoría; conserva las clasificaciones y el rango vigentes. El planificador
 * lee la frecuencia al programar cada ejecución, así que un barrido en curso no se interrumpe (criterio 3.3).
 */
@Slf4j
@Service
public class FrecuenciaBarridoService {

    static final String MENSAJE_EXITO = "Frecuencia de barrido actualizada correctamente";
    static final String MSG_FRECUENCIA_OBLIGATORIA = "La frecuencia es obligatoria";
    static final String MSG_FRECUENCIA_NO_ENTERA = "La frecuencia debe ser un número entero positivo";
    static final String MSG_UNIDAD_OBLIGATORIA = "La unidad de tiempo es obligatoria";
    static final String MSG_UNIDAD_INVALIDA = "La unidad de tiempo debe ser HORAS, DIAS o SEMANAS";
    static final String MSG_FUERA_DE_RANGO =
            "La frecuencia ingresada no es válida. Debe estar entre 1 hora y 30 días";
    static final String MSG_ERROR_PERSISTENCIA = "No fue posible guardar la configuración de frecuencia";

    /** Unidad → [valor máximo permitido, horas por unidad] (criterio 2.3: entre 1 hora y 30 días). */
    private static final Map<String, int[]> UNIDADES = Map.of(
            "HORAS", new int[] {720, 1},
            "DIAS", new int[] {30, 24},
            "SEMANAS", new int[] {4, 24 * 7});

    private final ConfiguracionRepository configuracionRepository;
    private final UsuarioRepository usuarioRepository;
    private final Clock clock;

    public FrecuenciaBarridoService(ConfiguracionRepository configuracionRepository,
                                    UsuarioRepository usuarioRepository, Clock clock) {
        this.configuracionRepository = configuracionRepository;
        this.usuarioRepository = usuarioRepository;
        this.clock = clock;
    }

    /**
     * Valida la frecuencia y la deja vigente para la siguiente programación del barrido.
     *
     * @param solicitud valor y unidad enviados por el administrador
     * @param usernameSesion usuario tomado del token JWT, para la auditoría
     * @return la frecuencia guardada, la fecha de actualización y el mensaje del PB
     * @throws FrecuenciaInvalidaException si el cuerpo incumple el criterio 2 (HTTP 400, sin persistir)
     * @throws PersistenciaConfiguracionException si falla la base de datos (HTTP 500, con rollback)
     */
    @Transactional
    public FrecuenciaBarridoResponseDTO actualizarFrecuencia(FrecuenciaBarridoRequestDTO solicitud,
                                                             String usernameSesion) {
        if (solicitud == null) {
            throw new FrecuenciaInvalidaException(MSG_FRECUENCIA_OBLIGATORIA);
        }
        BigInteger valor = validarValor(solicitud.valorFrecuencia());
        String unidad = validarUnidad(solicitud.unidadTiempo());
        int[] reglas = UNIDADES.get(unidad);
        if (valor.compareTo(BigInteger.valueOf(reglas[0])) > 0) {
            throw new FrecuenciaInvalidaException(MSG_FUERA_DE_RANGO);
        }
        int valorFrecuencia = valor.intValueExact();

        try {
            Configuracion actual = configuracionRepository.findByActivaTrue()
                    .orElseThrow(ConfiguracionNoEncontradaException::new);
            Usuario usuario = usuarioRepository.findByUsername(usernameSesion).orElse(null);
            LocalDateTime ahora = LocalDateTime.now(clock);
            String traceId = MDC.get("traceId");

            actual.setActiva(false);
            configuracionRepository.saveAndFlush(actual);
            configuracionRepository.saveAndFlush(Configuracion.builder()
                    .usuario(usuario)
                    .frecuenciaValor(valorFrecuencia)
                    .frecuenciaUnidad(unidad)
                    .frecuenciaHoras(valorFrecuencia * reglas[1])
                    .rangoCantidad(actual.getRangoCantidad())
                    .rangoUnidad(actual.getRangoUnidad())
                    .clasificaciones(actual.getClasificaciones() == null
                            ? List.of() : List.copyOf(actual.getClasificaciones()))
                    .activa(true)
                    .vigenteDesde(ahora)
                    .traceId(traceId)
                    .build());

            log.info("Auditoría HU-06 | usuario={} | fechaActualizacion={} | traceId={} | anterior={} {} -> nueva={} {}",
                    usernameSesion, ahora, traceId, actual.getFrecuenciaValor(), actual.getFrecuenciaUnidad(),
                    valorFrecuencia, unidad);
            return new FrecuenciaBarridoResponseDTO(valorFrecuencia, unidad, ahora, MENSAJE_EXITO);
        } catch (DataAccessException ex) {
            throw new PersistenciaConfiguracionException(MSG_ERROR_PERSISTENCIA, ex);
        }
    }

    /** Criterios 4.1 y 4.2: obligatorio y entero positivo (no se aceptan decimales ni texto). */
    private static BigInteger validarValor(JsonNode nodo) {
        if (nodo == null || nodo.isNull() || nodo.isMissingNode()) {
            throw new FrecuenciaInvalidaException(MSG_FRECUENCIA_OBLIGATORIA);
        }
        if (!nodo.isIntegralNumber() || nodo.bigIntegerValue().signum() <= 0) {
            throw new FrecuenciaInvalidaException(MSG_FRECUENCIA_NO_ENTERA);
        }
        return nodo.bigIntegerValue();
    }

    /** Criterios 4.3 y 4.4. Se acepta en minúsculas o con espacios y se guarda normalizada, como en HU-10. */
    private static String validarUnidad(String unidadTiempo) {
        if (unidadTiempo == null || unidadTiempo.isBlank()) {
            throw new FrecuenciaInvalidaException(MSG_UNIDAD_OBLIGATORIA);
        }
        String unidad = unidadTiempo.trim().toUpperCase(Locale.ROOT);
        if (!UNIDADES.containsKey(unidad)) {
            throw new FrecuenciaInvalidaException(MSG_UNIDAD_INVALIDA);
        }
        return unidad;
    }
}
