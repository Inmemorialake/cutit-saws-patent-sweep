package co.edu.univalle.patentsweep.service;

import co.edu.univalle.patentsweep.controller.dto.CriteriosBusquedaRequestDTO;
import co.edu.univalle.patentsweep.controller.dto.CriteriosBusquedaResponseDTO;
import co.edu.univalle.patentsweep.controller.dto.CriteriosVigentesResponseDTO;
import co.edu.univalle.patentsweep.controller.dto.FrecuenciaVigenteDTO;
import co.edu.univalle.patentsweep.controller.dto.RangoFechaRelativoDTO;
import co.edu.univalle.patentsweep.exception.ConfiguracionNoEncontradaException;
import co.edu.univalle.patentsweep.exception.CriteriosBusquedaInvalidosException;
import co.edu.univalle.patentsweep.exception.PersistenciaConfiguracionException;
import co.edu.univalle.patentsweep.model.ClasificacionPatente;
import co.edu.univalle.patentsweep.model.Configuracion;
import co.edu.univalle.patentsweep.model.Usuario;
import co.edu.univalle.patentsweep.repository.ConfiguracionRepository;
import co.edu.univalle.patentsweep.repository.UsuarioRepository;
import java.time.Clock;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import lombok.extern.slf4j.Slf4j;
import org.slf4j.MDC;
import org.springframework.dao.DataAccessException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Gestiona la lectura de frecuencia y criterios vigentes (HU-01, HU-02) y la actualización
 * transaccional de clasificaciones IPC/CPC y rango relativo de fechas (HU-10).
 */
@Slf4j
@Service
public class ConfiguracionService {

    static final String MENSAJE_EXITO = "Configuración de criterios de búsqueda actualizada correctamente";
    static final String MSG_CLASIFICACIONES_VACIAS = "Debe especificarse al menos una clasificación de patente";
    static final String MSG_MAX_CLASIFICACIONES = "No se pueden especificar más de 20 clasificaciones";
    static final String MSG_LONGITUD_O_REPETIDOS =
            "Las clasificaciones deben tener máximo 15 caracteres y no pueden repetirse";
    static final String MSG_CLASIFICACION_NO_RECONOCIDA = "Clasificación de patente no reconocida";
    static final String MSG_RANGO_INVALIDO =
            "El rango de fechas no es válido. Indique cantidad y unidad (MESES o ANOS)";
    static final String MENSAJE_CONSULTA_EXITO = "Criterios de búsqueda vigentes obtenidos correctamente";
    static final String MSG_ERROR_CONSULTA = "No fue posible obtener el estado de los criterios de búsqueda";
    static final String MSG_ERROR_PERSISTENCIA =
            "No fue posible guardar la configuración de criterios de búsqueda";

    private static final int MAX_CLASIFICACIONES = 20;
    private static final int MAX_CARACTERES_CODIGO = 15;
    private static final Duration FRECUENCIA_POR_DEFECTO = Duration.ofDays(1);
    private static final String UNIDAD_HORAS = "HORAS";
    private static final String UNIDAD_SEMANAS = "SEMANAS";

    private final ConfiguracionRepository configuracionRepository;
    private final CatalogoClasificacionCacheService catalogoClasificacionCache;
    private final UsuarioRepository usuarioRepository;
    private final Clock clock;

    /**
     * Construye el servicio de configuración con sus dependencias de persistencia, caché y reloj.
     *
     * @param configuracionRepository repositorio de configuraciones del barrido
     * @param catalogoClasificacionCache auxiliar cacheado del catálogo IPC/CPC
     * @param usuarioRepository repositorio de usuarios para registrar al responsable del cambio
     * @param clock reloj del sistema o de prueba para determinar la fecha de vigencia
     */
    public ConfiguracionService(
            ConfiguracionRepository configuracionRepository,
            CatalogoClasificacionCacheService catalogoClasificacionCache,
            UsuarioRepository usuarioRepository,
            Clock clock) {
        this.configuracionRepository = configuracionRepository;
        this.catalogoClasificacionCache = catalogoClasificacionCache;
        this.usuarioRepository = usuarioRepository;
        this.clock = clock;
    }

    /**
     * Obtiene la configuración activa vigente en base de datos.
     *
     * @return configuración activa actual
     * @throws ConfiguracionNoEncontradaException si no existe una configuración activa
     */
    public Configuracion criteriosVigentes() {
        return configuracionRepository.findByActivaTrue().orElseThrow(ConfiguracionNoEncontradaException::new);
    }

    /**
     * HU-11: devuelve la configuración activa (criterios de HU-10 y frecuencia de HU-06). Si nunca se
     * modificó, es la configuración inicial precargada por la migración.
     *
     * @return clasificaciones, rango relativo, frecuencia y fecha de vigencia
     * @throws PersistenciaConfiguracionException si falla la lectura o no existe configuración activa
     */
    @Transactional(readOnly = true)
    public CriteriosVigentesResponseDTO consultarCriteriosVigentes() {
        try {
            Configuracion actual = criteriosVigentes();
            List<String> clasificaciones = actual.getClasificaciones() == null
                    ? List.of()
                    : List.copyOf(actual.getClasificaciones());
            return new CriteriosVigentesResponseDTO(
                    clasificaciones,
                    extraerRangoAnterior(actual),
                    new FrecuenciaVigenteDTO(actual.getFrecuenciaValor(), actual.getFrecuenciaUnidad()),
                    actual.getVigenteDesde(),
                    MENSAJE_CONSULTA_EXITO);
        } catch (DataAccessException | ConfiguracionNoEncontradaException ex) {
            throw new PersistenciaConfiguracionException(MSG_ERROR_CONSULTA, ex);
        }
    }

    /**
     * Calcula la frecuencia vigente del planificador (P08, HU-01-1A). Si no hay configuración
     * activa, retorna 1 día por defecto. Se consulta en cada ejecución para aplicar cambios sin
     * interrumpir ciclos ya iniciados.
     *
     * @return duración del intervalo vigente entre barridos
     */
    public Duration frecuenciaVigente() {
        return configuracionRepository.findByActivaTrue()
                .map(this::aDuracion)
                .orElse(FRECUENCIA_POR_DEFECTO);
    }

    /**
     * Valida y reemplaza en una transacción los criterios de búsqueda (clasificaciones IPC/CPC y
     * rango relativo opcional), conservando la configuración anterior inactiva y registrando la
     * auditoría del cambio.
     *
     * @param solicitud nuevos criterios de búsqueda solicitados por el administrador
     * @param usernameSesion nombre de usuario obtenido del token JWT de la sesión
     * @return respuesta con los criterios vigentes, fecha de vigencia y mensaje de confirmación
     * @throws CriteriosBusquedaInvalidosException si algún criterio o rango incumple las reglas de HU-10
     * @throws PersistenciaConfiguracionException si ocurre un fallo al persistir en base de datos
     */
    @Transactional
    public CriteriosBusquedaResponseDTO actualizarCriteriosBusqueda(
            CriteriosBusquedaRequestDTO solicitud, String usernameSesion) {
        if (solicitud == null) {
            throw new CriteriosBusquedaInvalidosException(MSG_CLASIFICACIONES_VACIAS);
        }

        List<String> clasificaciones = validarClasificaciones(solicitud.clasificaciones());
        RangoFechaRelativoDTO rangoNormalizado = validarYNormalizarRango(solicitud.rangoFechaRelativo());

        try {
            Configuracion actual = configuracionRepository.findByActivaTrue()
                    .orElseThrow(ConfiguracionNoEncontradaException::new);

            List<String> clasificacionesAnteriores = actual.getClasificaciones() == null
                    ? List.of()
                    : List.copyOf(actual.getClasificaciones());
            RangoFechaRelativoDTO rangoAnterior = extraerRangoAnterior(actual);

            Usuario usuario = usuarioRepository.findByUsername(usernameSesion).orElse(null);
            LocalDateTime ahora = LocalDateTime.now(clock);
            String traceId = MDC.get("traceId");

            actual.setActiva(false);
            configuracionRepository.saveAndFlush(actual);

            Configuracion nueva = construirNuevaConfiguracion(
                    actual, usuario, clasificaciones, rangoNormalizado, ahora, traceId);
            configuracionRepository.saveAndFlush(nueva);

            log.info(
                    "Auditoría HU-10 | usuario={} | fechaVigencia={} | traceId={} | "
                            + "anteriorClasificaciones={} anteriorRango={} -> nuevasClasificaciones={} nuevoRango={}",
                    usernameSesion,
                    ahora,
                    traceId,
                    clasificacionesAnteriores,
                    rangoAnterior,
                    clasificaciones,
                    rangoNormalizado
            );

            return new CriteriosBusquedaResponseDTO(
                    List.copyOf(clasificaciones),
                    rangoNormalizado,
                    ahora,
                    MENSAJE_EXITO
            );
        } catch (DataAccessException ex) {
            throw new PersistenciaConfiguracionException(MSG_ERROR_PERSISTENCIA, ex);
        }
    }

    private RangoFechaRelativoDTO extraerRangoAnterior(Configuracion actual) {
        if (actual.getRangoCantidad() == null) {
            return null;
        }
        if (actual.getRangoUnidad() == null) {
            return null;
        }
        return new RangoFechaRelativoDTO(actual.getRangoCantidad(), actual.getRangoUnidad());
    }

    private Configuracion construirNuevaConfiguracion(
            Configuracion actual,
            Usuario usuario,
            List<String> clasificaciones,
            RangoFechaRelativoDTO rangoNormalizado,
            LocalDateTime ahora,
            String traceId) {
        return Configuracion.builder()
                .usuario(usuario)
                .frecuenciaValor(actual.getFrecuenciaValor())
                .frecuenciaUnidad(actual.getFrecuenciaUnidad())
                .frecuenciaHoras(actual.getFrecuenciaHoras())
                .rangoCantidad(rangoNormalizado != null ? rangoNormalizado.cantidad() : null)
                .rangoUnidad(rangoNormalizado != null ? rangoNormalizado.unidad() : null)
                .clasificaciones(List.copyOf(clasificaciones))
                .activa(true)
                .vigenteDesde(ahora)
                .traceId(traceId)
                .build();
    }

    private List<String> validarClasificaciones(List<String> codigos) {
        if (codigos == null || codigos.isEmpty()) {
            throw new CriteriosBusquedaInvalidosException(MSG_CLASIFICACIONES_VACIAS);
        }
        if (codigos.size() > MAX_CLASIFICACIONES) {
            throw new CriteriosBusquedaInvalidosException(MSG_MAX_CLASIFICACIONES);
        }

        Set<String> vistos = new HashSet<>();
        List<String> normalizados = new ArrayList<>(codigos.size());
        for (String codigo : codigos) {
            validarCodigoIndividual(codigo);
            String normalizado = codigo.trim().toUpperCase(Locale.ROOT);
            if (!vistos.add(normalizado)) {
                throw new CriteriosBusquedaInvalidosException(MSG_LONGITUD_O_REPETIDOS);
            }
            normalizados.add(normalizado);
        }

        List<String> codigosOrdenados = vistos.stream().sorted().toList();
        List<ClasificacionPatente> encontrados = catalogoClasificacionCache.buscarPorCodigos(codigosOrdenados);

        Set<String> existentesEnCatalogo = new HashSet<>();
        for (ClasificacionPatente item : encontrados) {
            if (item.getCodigo() != null) {
                existentesEnCatalogo.add(item.getCodigo().trim().toUpperCase(Locale.ROOT));
            }
        }

        for (String codigo : vistos) {
            if (!existentesEnCatalogo.contains(codigo)) {
                throw new CriteriosBusquedaInvalidosException(MSG_CLASIFICACION_NO_RECONOCIDA);
            }
        }

        return List.copyOf(normalizados);
    }

    private void validarCodigoIndividual(String codigo) {
        if (codigo == null || codigo.isBlank() || codigo.length() > MAX_CARACTERES_CODIGO) {
            throw new CriteriosBusquedaInvalidosException(MSG_LONGITUD_O_REPETIDOS);
        }
    }

    private RangoFechaRelativoDTO validarYNormalizarRango(RangoFechaRelativoDTO rango) {
        if (rango == null) {
            return null;
        }
        if (rango.cantidad() == null || rango.cantidad() <= 0
                || rango.unidad() == null || rango.unidad().isBlank()) {
            throw new CriteriosBusquedaInvalidosException(MSG_RANGO_INVALIDO);
        }
        String unidadUpper = rango.unidad().trim().toUpperCase(Locale.ROOT);
        if (!"MESES".equals(unidadUpper) && !"ANOS".equals(unidadUpper)) {
            throw new CriteriosBusquedaInvalidosException(MSG_RANGO_INVALIDO);
        }
        return new RangoFechaRelativoDTO(rango.cantidad(), unidadUpper);
    }

    private Duration aDuracion(Configuracion configuracion) {
        int valor = configuracion.getFrecuenciaValor() > 0 ? configuracion.getFrecuenciaValor() : 1;
        String unidad = configuracion.getFrecuenciaUnidad() == null
                ? "DIAS" : configuracion.getFrecuenciaUnidad().toUpperCase(Locale.ROOT);
        return switch (unidad) {
            case UNIDAD_HORAS -> Duration.ofHours(valor);
            case UNIDAD_SEMANAS -> Duration.ofDays(valor * 7L);
            default -> Duration.ofDays(valor);
        };
    }
}
