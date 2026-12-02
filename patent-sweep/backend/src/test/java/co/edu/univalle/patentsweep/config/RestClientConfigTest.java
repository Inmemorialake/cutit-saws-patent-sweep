package co.edu.univalle.patentsweep.config;

import static org.assertj.core.api.Assertions.assertThat;

import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.web.client.RestClient;

class RestClientConfigTest {

    @Test
    @DisplayName("El cliente de Materiales agrega X-API-Key cuando está configurada")
    void deberiaAgregarLaApiKey() throws IOException {
        AtomicReference<String> apiKey = new AtomicReference<>();

        withServer(apiKey, puerto -> {
            RestClient restClient = RestClientConfig.configurarMateriales(
                            RestClient.builder(), "http://localhost:" + puerto, 5, 20, "clave-de-prueba")
                    .build();
            restClient.get().uri("/formulas/aprobadas").retrieve().toBodilessEntity();
        });

        assertThat(apiKey.get()).isEqualTo("clave-de-prueba");
    }

    @Test
    @DisplayName("Sin clave, el cliente de Materiales no agrega X-API-Key")
    void deberiaOmitirLaApiKeyCuandoEstaVacia() throws IOException {
        AtomicReference<String> apiKey = new AtomicReference<>();

        withServer(apiKey, puerto -> {
            RestClient restClient = RestClientConfig.configurarMateriales(
                            RestClient.builder(), "http://localhost:" + puerto, 5, 20, "")
                    .build();
            restClient.get().uri("/formulas/aprobadas").retrieve().toBodilessEntity();
        });

        assertThat(apiKey.get()).isNull();
    }

    private static void withServer(AtomicReference<String> apiKey, ConsumerConPuerto accion) throws IOException {
        HttpServer servidor = HttpServer.create(new InetSocketAddress("localhost", 0), 0);
        servidor.createContext("/formulas/aprobadas", intercambio -> {
            apiKey.set(intercambio.getRequestHeaders().getFirst("X-API-Key"));
            intercambio.sendResponseHeaders(204, -1);
            intercambio.close();
        });
        servidor.start();
        try {
            accion.accept(servidor.getAddress().getPort());
        } finally {
            servidor.stop(0);
        }
    }

    @FunctionalInterface
    private interface ConsumerConPuerto {
        void accept(int puerto);
    }
}
