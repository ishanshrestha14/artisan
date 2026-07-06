package com.artisan.crust.config;

import com.artisan.crust.entity.Role;
import com.artisan.crust.entity.User;
import com.artisan.crust.repository.UserRepository;
import com.artisan.crust.service.AuthService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

/**
 * Creates (or promotes) the bootstrap ADMIN account at startup when
 * ADMIN_EMAIL / ADMIN_PASSWORD are configured. No-op otherwise, so tests and
 * plain local runs are unaffected. An existing user's password is never touched.
 */
@Component
public class AdminBootstrap implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(AdminBootstrap.class);

    private final UserRepository users;
    private final PasswordEncoder passwordEncoder;
    private final AdminBootstrapProperties props;

    public AdminBootstrap(UserRepository users, PasswordEncoder passwordEncoder,
                          AdminBootstrapProperties props) {
        this.users = users;
        this.passwordEncoder = passwordEncoder;
        this.props = props;
    }

    @Override
    public void run(ApplicationArguments args) {
        if (!props.configured()) {
            return;
        }
        String email = AuthService.normalize(props.email());
        users.findByEmail(email).ifPresentOrElse(existing -> {
            if (existing.getRole() != Role.ADMIN) {
                existing.setRole(Role.ADMIN);
                users.save(existing);
                log.info("Bootstrap: promoted existing user {} to ADMIN", email);
            }
        }, () -> {
            User admin = new User();
            admin.setEmail(email);
            admin.setPasswordHash(passwordEncoder.encode(props.password()));
            admin.setFullName("Administrator");
            admin.setRole(Role.ADMIN);
            users.save(admin);
            log.info("Bootstrap: created ADMIN user {}", email);
        });
    }
}
