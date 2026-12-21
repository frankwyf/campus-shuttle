package app.shuttle;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
    "spring.profiles.active=demo", "server.address=127.0.0.1", "SHUTTLE_DEMO_PASSWORD=integration-test-password",
    "spring.datasource.url=jdbc:h2:mem:http-errors;MODE=MySQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1"
})
class HttpErrorIntegrationTest {
    @LocalServerPort int port;
    @Autowired AuthService auth;

    @Test
    void errorsKeepTheirStatusAcrossServletDispatch() throws Exception {
        String token = auth.login("passenger", "integration-test-password", UUID.randomUUID().toString()).token();
        try (var client = HttpClient.newHttpClient()) {
            var noRoute = HttpRequest.newBuilder(URI.create("http://localhost:" + port
                + "/api/journeys?origin=library&destination=north&departure=" + Instant.now().getEpochSecond()))
                .header("Authorization", "Bearer " + token).GET().build();
            assertThat(client.send(noRoute, HttpResponse.BodyHandlers.ofString()).statusCode()).isEqualTo(404);
            var anonymous = HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/api/bookings")).GET().build();
            assertThat(client.send(anonymous, HttpResponse.BodyHandlers.ofString()).statusCode()).isEqualTo(401);
        } finally {
            auth.logout(token);
        }
    }
}
