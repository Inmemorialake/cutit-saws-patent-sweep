package co.edu.univalle.patentsweep.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.DateTimeException;
import java.time.ZoneId;
import java.util.TimeZone;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** ADR-013: la aplicación registra y muestra las fechas en hora de Colombia. */
class ZonaHorariaTest {

    private TimeZone original;

    @BeforeEach
    void guardarZona() {
        original = TimeZone.getDefault();
    }

    @AfterEach
    void restaurarZona() {
        TimeZone.setDefault(original);
    }

    @Test
    @DisplayName("sin valor usa America/Bogota")
    void deberiaUsarColombiaPorDefecto() {
        assertThat(ZonaHoraria.resolver(null)).isEqualTo(ZoneId.of("America/Bogota"));
        assertThat(ZonaHoraria.resolver("  ")).isEqualTo(ZoneId.of("America/Bogota"));
    }

    @Test
    @DisplayName("respeta una zona configurada y la deja como predeterminada de la JVM")
    void deberiaAplicarLaZonaConfigurada() {
        ZoneId zona = ZonaHoraria.aplicarPorDefecto(" America/Lima ");

        assertThat(zona).isEqualTo(ZoneId.of("America/Lima"));
        assertThat(TimeZone.getDefault().toZoneId()).isEqualTo(ZoneId.of("America/Lima"));
    }

    @Test
    @DisplayName("falla con una zona inexistente en vez de seguir en UTC sin avisar")
    void deberiaFallarConUnaZonaInvalida() {
        assertThatThrownBy(() -> ZonaHoraria.resolver("Marte/Olympus")).isInstanceOf(DateTimeException.class);
    }

    @Test
    @DisplayName("el reloj de la aplicación usa la zona configurada")
    void deberiaCrearElRelojEnLaZonaConfigurada() {
        assertThat(new ClockConfig().reloj("America/Bogota").getZone()).isEqualTo(ZoneId.of("America/Bogota"));
    }
}
