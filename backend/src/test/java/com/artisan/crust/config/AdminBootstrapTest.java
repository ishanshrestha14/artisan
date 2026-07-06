package com.artisan.crust.config;

import com.artisan.crust.AbstractIntegrationTest;
import com.artisan.crust.entity.Role;
import com.artisan.crust.entity.User;
import com.artisan.crust.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.DefaultApplicationArguments;
import org.springframework.security.crypto.password.PasswordEncoder;

import static org.assertj.core.api.Assertions.assertThat;

class AdminBootstrapTest extends AbstractIntegrationTest {

    @Autowired UserRepository users;
    @Autowired PasswordEncoder passwordEncoder;

    @BeforeEach
    void clean() {
        users.deleteAll();
    }

    private void run(String email, String password) throws Exception {
        new AdminBootstrap(users, passwordEncoder, new AdminBootstrapProperties(email, password))
                .run(new DefaultApplicationArguments());
    }

    @Test
    void createsAdminWhenConfiguredAndMissing() throws Exception {
        run("Boss@Artisan.test", "supersecret1");

        User admin = users.findByEmail("boss@artisan.test").orElseThrow();
        assertThat(admin.getRole()).isEqualTo(Role.ADMIN);
        assertThat(admin.isEnabled()).isTrue();
        assertThat(passwordEncoder.matches("supersecret1", admin.getPasswordHash())).isTrue();
    }

    @Test
    void promotesExistingUserWithoutTouchingPassword() throws Exception {
        User existing = new User();
        existing.setEmail("promo@artisan.test");
        existing.setPasswordHash(passwordEncoder.encode("originalpw1"));
        existing.setRole(Role.CUSTOMER);
        users.save(existing);

        run("promo@artisan.test", "differentpw1");

        User promoted = users.findByEmail("promo@artisan.test").orElseThrow();
        assertThat(promoted.getRole()).isEqualTo(Role.ADMIN);
        assertThat(passwordEncoder.matches("originalpw1", promoted.getPasswordHash())).isTrue();
    }

    @Test
    void noOpWhenUnset() throws Exception {
        run("", "");
        run(null, null);
        assertThat(users.count()).isZero();
    }

    @Test
    void idempotentWhenAdminAlreadyExists() throws Exception {
        run("boss@artisan.test", "supersecret1");
        run("boss@artisan.test", "supersecret1");
        assertThat(users.count()).isEqualTo(1);
    }
}
