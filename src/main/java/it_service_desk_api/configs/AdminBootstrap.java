package it_service_desk_api.configs;

import it_service_desk_api.entities.Users;
import it_service_desk_api.entities.enums.Roles;
import it_service_desk_api.repositories.UsersRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.CommandLineRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.Locale;

@Configuration
public class AdminBootstrap {

    // Creates the first admin from ADMIN_EMAIL / ADMIN_PASSWORD, since no public endpoint can.
    // It does nothing when the variables are empty or the account already exists.
    @Bean
    public CommandLineRunner createFirstAdmin(
            UsersRepository usersRepository,
            PasswordEncoder passwordEncoder,
            @Value("${api.security.admin.email:}") String email,
            @Value("${api.security.admin.password:}") String password
    ) {
        return args -> {
            if (email.isBlank() || password.isBlank()) {
                return;
            }
            if (password.length() < 8 || password.getBytes().length > 72) {
                throw new IllegalStateException("ADMIN_PASSWORD must contain between 8 and 72 bytes");
            }
            String normalized = email.trim().toLowerCase(Locale.ROOT);
            if (!usersRepository.existsByEmail(normalized)) {
                usersRepository.save(new Users("Administrator", normalized, passwordEncoder.encode(password), Roles.ADMIN));
            }
        };
    } // end of createFirstAdmin method
} // end of class body
