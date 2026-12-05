package co.edu.univalle.patentsweep.config;

import java.time.ZoneId;
import java.util.TimeZone;

/**
 * Zona horaria de la aplicación (ADR-013): todas las fechas se registran y se muestran en hora de Colombia (UTC-5).
 * Se fija como zona por defecto de la JVM antes de arrancar Spring, para que la usen también las entidades que llaman
 * a {@code LocalDateTime.now()} y la sesión de PostgreSQL (el driver la toma de la JVM).
 */
public final class ZonaHoraria {

    /** Variable de entorno que permite cambiarla; por defecto, America/Bogota. */
    public static final String VARIABLE = "ZONA_HORARIA";
    public static final String POR_DEFECTO = "America/Bogota";

    private ZonaHoraria() {
    }

    /** Devuelve la zona indicada o la de Colombia si el valor está vacío. Falla si el identificador no existe. */
    public static ZoneId resolver(String valor) {
        return ZoneId.of(valor == null || valor.isBlank() ? POR_DEFECTO : valor.trim());
    }

    /** Deja la zona como predeterminada de la JVM y la devuelve. */
    public static ZoneId aplicarPorDefecto(String valor) {
        ZoneId zona = resolver(valor);
        TimeZone.setDefault(TimeZone.getTimeZone(zona));
        return zona;
    }
}
