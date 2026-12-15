package it_service_desk_api.configs;

import it_service_desk_api.entities.Users;
import it_service_desk_api.entities.enums.Roles;
import it_service_desk_api.repositories.UsersRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.CommandLineRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.nio.charset.StandardCharsets;
import java.util.Locale;

@Configuration
public class AdminBootstrap {

    private static final Logger log = LoggerFactory.getLogger(AdminBootstrap.class);

    // Creates the first admin from ADMIN_EMAIL / ADMIN_PASSWORD, since no public endpoint can.
    // Every outcome is logged, because a silent skip is hard to tell apart from a missing variable.
    @Bean
    public CommandLineRunner createFirstAdmin(
            UsersRepository usersRepository,
            PasswordEncoder passwordEncoder,
            @Value("${api.security.admin.email:}") String email,
            @Value("${api.security.admin.password:}") String password
    ) {
        return args -> {
            if (email.isBlank() || password.isBlank()) {
                log.warn("First admin NOT created: ADMIN_EMAIL and/or ADMIN_PASSWORD are not visible to this process. "
                        + "Set them in the same terminal (or IDE run configuration) that starts the application.");
                return;
            }
            int passwordBytes = password.getBytes(StandardCharsets.UTF_8).length;
            if (passwordBytes < 8 || passwordBytes > 72) {
                throw new IllegalStateException("ADMIN_PASSWORD must contain between 8 and 72 bytes");
            }

            String normalized = email.trim().toLowerCase(Locale.ROOT);
            Users existing = usersRepository.findByEmail(normalized).orElse(null);
            if (existing == null) {
                usersRepository.save(new Users("Administrator", normalized, passwordEncoder.encode(password), Roles.ADMIN));
                log.info("First admin created: {}", normalized);
            } else {
                // The existing account is left untouched, including its password and role.
                log.warn("First admin NOT created: {} already exists with role {}. Its password was not changed. "
                        + "Log in with that account's own password, or use a different ADMIN_EMAIL.",
                        normalized, existing.getRole());
            }
        };
    } // end of createFirstAdmin method
} // end of class body
