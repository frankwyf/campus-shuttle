package app.shuttle;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

@SpringBootApplication(exclude = org.springframework.boot.security.autoconfigure.UserDetailsServiceAutoConfiguration.class)
public class ShuttleApplication {
    public static void main(String[] args) {
        SpringApplication.run(ShuttleApplication.class, args);
    }
}
