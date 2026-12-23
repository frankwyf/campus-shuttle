package app.shuttle;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import static org.assertj.core.api.Assertions.*;

class ClientAddressTest {
    @Test
    void acceptsOnlyOneAddressFromTheConfiguredPeer() {
        var resolver = new ClientAddress("172.30.91.3");
        var request = new MockHttpServletRequest();
        request.setRemoteAddr("172.30.91.3");
        request.addHeader("X-Forwarded-For", "192.0.2.10");
        assertThat(resolver.resolve(request)).isEqualTo("192.0.2.10");
        request.setRemoteAddr("192.0.2.11");
        assertThat(resolver.resolve(request)).isEqualTo("192.0.2.11");
        request.setRemoteAddr("172.30.91.3");
        request.removeHeader("X-Forwarded-For");
        for (String invalid : new String[]{"192.0.2.10, 192.0.2.11", "example.com", "", "999.0.0.1"}) {
            request.removeHeader("X-Forwarded-For");
            request.addHeader("X-Forwarded-For", invalid);
            assertThat(resolver.resolve(request)).isEqualTo("172.30.91.3");
        }
        assertThat(new ClientAddress("").resolve(request)).isEqualTo("172.30.91.3");
        assertThatThrownBy(() -> new ClientAddress("proxy.example")).isInstanceOf(IllegalArgumentException.class);
    }
}
