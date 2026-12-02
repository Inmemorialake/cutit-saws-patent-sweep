package co.edu.univalle.patentsweep.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.Set;
import org.slf4j.MDC;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.config.annotation.authentication.configuration.AuthenticationConfiguration;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.security.web.header.writers.DelegatingRequestMatcherHeaderWriter;
import org.springframework.security.web.header.writers.StaticHeadersWriter;
import org.springframework.security.web.util.matcher.RequestMatcher;

/**
 * Seguridad (P26 y P27, DA-11): sesión sin estado con JWT y control de acceso por rol
 * mediante {@code @PreAuthorize}. El health check y la documentación son públicos. Las métricas
 * ({@code /actuator/prometheus}) solo se sirven en el puerto de management, que no se publica fuera de
 * la red de Docker: ahí Prometheus las lee sin credenciales; en cualquier otro puerto exigen JWT
 * (ADR-008, ADR-010). CSRF se desactiva porque el API es sin estado y el JWT viaja en la cabecera,
 * sin cookies de sesión.
 */
@Configuration
@EnableWebSecurity
@EnableMethodSecurity
public class SecurityConfig {

    private static final String[] RUTAS_PUBLICAS = {
        "/", "/index.html", "/estilos.css", "/app.js", "/tema.js", "/favicon.svg", "/favicon.ico", "/fuentes/**",
        "/api/v1/auth/login",
        "/actuator/health",
        "/swagger-ui.html",
        "/swagger-ui/**",
        "/v3/api-docs/**"
    };

    private static final String RUTA_METRICAS = "/actuator/prometheus";

    /** Páginas HTML de la GUI. Swagger UI usa estilos en línea, así que la política no se le aplica. */
    private static final Set<String> PAGINAS_GUI = Set.of("/", "/index.html");

    /**
     * Content-Security-Policy de la GUI (auditoría del frontend, S-01): solo recursos propios, sin scripts ni estilos
     * en línea, sin marcos. Si un XSS lograra inyectar marcado, no podría ejecutar código ni enviar el token afuera.
     */
    static final String POLITICA_GUI = "default-src 'self'; script-src 'self'; style-src 'self'; img-src 'self' data:; "
            + "connect-src 'self'; font-src 'self'; object-src 'none'; base-uri 'none'; frame-ancestors 'none'; "
            + "form-action 'self'";

    @Bean
    @SuppressWarnings("java:S4502")
    public SecurityFilterChain cadenaDeFiltros(HttpSecurity http, JwtAuthFilter jwtAuthFilter,
                                               ObjectMapper objectMapper,
                                               @Value("${management.server.port:-1}") int puertoManagement)
            throws Exception {
        // Solo por el puerto interno de management: si alguien publicara ese puerto por error o
        // igualara los puertos, las métricas seguirían pidiendo JWT en el puerto público.
        RequestMatcher metricasInternas = peticion -> puertoManagement > 0
                && peticion.getLocalPort() == puertoManagement
                && RUTA_METRICAS.equals(peticion.getRequestURI());
        http.csrf(AbstractHttpConfigurer::disable)
                .sessionManagement(sesion -> sesion.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(rutas -> rutas
                        .requestMatchers(RUTAS_PUBLICAS).permitAll()
                        .requestMatchers(metricasInternas).permitAll()
                        .anyRequest().authenticated())
                .exceptionHandling(errores -> errores
                        .authenticationEntryPoint((peticion, respuesta, ex) -> escribir(respuesta, objectMapper,
                                HttpStatus.UNAUTHORIZED, "No autenticado", "Debe iniciar sesión para continuar"))
                        .accessDeniedHandler((peticion, respuesta, ex) -> escribir(respuesta, objectMapper,
                                HttpStatus.FORBIDDEN, "Acceso denegado",
                                "No tiene permisos para realizar esta operación")))
                .headers(cabeceras -> cabeceras.addHeaderWriter(new DelegatingRequestMatcherHeaderWriter(
                        peticion -> PAGINAS_GUI.contains(peticion.getRequestURI()),
                        new StaticHeadersWriter("Content-Security-Policy", POLITICA_GUI))))
                .addFilterBefore(jwtAuthFilter, UsernamePasswordAuthenticationFilter.class);
        return http.build();
    }

    @Bean
    public JwtAuthFilter filtroJwt(JwtProvider jwtProvider) {
        return new JwtAuthFilter(jwtProvider);
    }

    @Bean
    public PasswordEncoder codificadorDeClaves() {
        return new BCryptPasswordEncoder();
    }

    @Bean
    public AuthenticationManager gestorDeAutenticacion(AuthenticationConfiguration configuracion)
            throws Exception {
        return configuracion.getAuthenticationManager();
    }

    private static void escribir(HttpServletResponse respuesta, ObjectMapper objectMapper, HttpStatus estado,
                                 String titulo, String detalle) throws IOException {
        ProblemDetail problema = ProblemDetail.forStatusAndDetail(estado, detalle);
        problema.setTitle(titulo);
        problema.setProperty("traceId", MDC.get("traceId"));
        respuesta.setStatus(estado.value());
        respuesta.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
        objectMapper.writeValue(respuesta.getOutputStream(), problema);
    }
}
