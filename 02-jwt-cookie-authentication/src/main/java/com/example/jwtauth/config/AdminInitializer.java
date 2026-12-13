package com.example.jwtauth.config;

import com.example.jwtauth.model.User;
import com.example.jwtauth.model.enums.Role;
import com.example.jwtauth.repository.UserRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.CommandLineRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

import java.util.EnumSet;
import java.util.Locale;

/*
 * Creates the first ADMIN at start-up when the database has none, from app.admin.* in
 * application.properties (ADMIN_NAME, ADMIN_EMAIL, ADMIN_PASSWORD environment variables).
 * Public registration always gives USER, so this is how the first admin appears.
 * After that, an admin creates other admins with POST /api/admin/users.
 */
@Component
public class AdminInitializer implements CommandLineRunner {
    private static final Logger log = LoggerFactory.getLogger(AdminInitializer.class);
    private static final String DEV_PASSWORD = "Admin@12345";

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final String name;
    private final String email;
    private final String password;

    public AdminInitializer(UserRepository userRepository,
                            PasswordEncoder passwordEncoder,
                            @Value("${app.admin.name}") String name,
                            @Value("${app.admin.email}") String email,
                            @Value("${app.admin.password}") String password) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.name = name;
        this.email = email.trim().toLowerCase(Locale.ROOT);
        this.password = password;
    }

    @Override
    public void run(String... args) {
        if (userRepository.countByRolesContaining(Role.ADMIN) > 0) {
            return; // an admin already exists: never overwrite it
        }
        if (userRepository.existsByEmail(email)) {
            log.warn("No ADMIN exists and {} is a normal account. Promote it in MongoDB or set ADMIN_EMAIL.", email);
            return;
        }
        userRepository.save(new User(name, email, passwordEncoder.encode(password), EnumSet.of(Role.ADMIN)));
        log.info("Created the default ADMIN account {}", email);
        if (DEV_PASSWORD.equals(password)) {
            log.warn("The default ADMIN uses the development password. Set ADMIN_PASSWORD outside local development.");
        }
    }
}
