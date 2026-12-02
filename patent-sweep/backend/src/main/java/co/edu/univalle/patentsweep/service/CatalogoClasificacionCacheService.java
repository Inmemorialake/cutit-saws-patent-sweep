package co.edu.univalle.patentsweep.service;

import co.edu.univalle.patentsweep.config.CacheConfig;
import co.edu.univalle.patentsweep.model.ClasificacionPatente;
import co.edu.univalle.patentsweep.repository.ClasificacionPatenteRepository;
import java.util.List;
import java.util.Locale;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Service;

/**
 * Servicio auxiliar de caché en memoria (P15 Cache-aside) para consultar el catálogo
 * local de clasificaciones IPC/CPC ({@code clasificacion_patente}) mediante Caffeine.
 */
@Service
public class CatalogoClasificacionCacheService {

    private final ClasificacionPatenteRepository clasificacionPatenteRepository;

    /**
     * Crea el servicio auxiliar de caché para el catálogo de clasificaciones de patentes.
     *
     * @param clasificacionPatenteRepository repositorio de acceso a {@code clasificacion_patente}
     */
    public CatalogoClasificacionCacheService(ClasificacionPatenteRepository clasificacionPatenteRepository) {
        this.clasificacionPatenteRepository = clasificacionPatenteRepository;
    }

    /**
     * Busca las clasificaciones IPC/CPC correspondientes a los códigos indicados y almacena
     * el resultado en la caché {@link CacheConfig#CATALOGO_CLASIFICACIONES} según los códigos
     * normalizados.
     *
     * @param codigos lista de códigos IPC/CPC a consultar
     * @return lista de clasificaciones encontradas en el catálogo local
     */
    @Cacheable(
            cacheNames = CacheConfig.CATALOGO_CLASIFICACIONES,
            key = "'codigos:' + #codigos.toString()"
    )
    public List<ClasificacionPatente> buscarPorCodigos(List<String> codigos) {
        List<String> normalizados = codigos.stream()
                .map(codigo -> codigo.trim().toUpperCase(Locale.ROOT))
                .distinct()
                .sorted()
                .toList();
        return clasificacionPatenteRepository.findByCodigoIn(normalizados);
    }
}
