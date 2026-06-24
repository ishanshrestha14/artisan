package com.artisan.crust.entity;

import com.artisan.crust.AbstractIntegrationTest;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.annotation.Transactional;

import static org.assertj.core.api.Assertions.assertThat;

@Transactional
class UserEntityTest extends AbstractIntegrationTest {

    @Autowired
    EntityManager em;

    @Test
    void persistsUserAndPopulatesDbManagedColumns() {
        User user = new User();
        user.setEmail("owner@artisan.test");
        user.setPasswordHash("hashed-pw");
        user.setRole(Role.ADMIN);

        em.persist(user);
        em.flush();
        em.refresh(user);

        assertThat(user.getId()).isNotNull();
        assertThat(user.getRole()).isEqualTo(Role.ADMIN);
        assertThat(user.isEnabled()).isTrue();
        assertThat(user.getCreatedAt()).isNotNull();
        assertThat(user.getUpdatedAt()).isNotNull();
    }
}
