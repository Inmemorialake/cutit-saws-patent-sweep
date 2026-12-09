package co.edu.univalle.patentsweep.config;

import java.time.Clock;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Reloj inyectable en hora de Colombia (ADR-013): permite probar la lógica que depende de la fecha actual. */
@Configuration
public class ClockConfig {

    @Bean
    public Clock reloj(@Value("${patentsweep.zona-horaria:" + ZonaHoraria.POR_DEFECTO + "}") String zona) {
        return Clock.system(ZonaHoraria.resolver(zona));
    }
}
