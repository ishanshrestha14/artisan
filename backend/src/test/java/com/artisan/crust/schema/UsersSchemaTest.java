package com.artisan.crust.schema;

import com.artisan.crust.AbstractIntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;

import java.time.OffsetDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class UsersSchemaTest extends AbstractIntegrationTest {

    @Autowired
    JdbcTemplate jdbc;

    @Test
    void usersTableHasExpectedColumns() {
        List<String> columns = jdbc.queryForList(
                "SELECT column_name FROM information_schema.columns WHERE table_name = 'users' AND table_schema = 'public'",
                String.class);
        assertThat(columns).containsExactlyInAnyOrder(
                "id", "email", "password_hash", "full_name",
                "role", "enabled", "created_at", "updated_at");
    }

    @Test
    void emailMustBeUnique() {
        String email = "uniq-" + java.util.UUID.randomUUID() + "@x.com";
        jdbc.update("INSERT INTO users(email, password_hash) VALUES (?, 'h')", email);
        assertThatThrownBy(() -> jdbc.update(
                "INSERT INTO users(email, password_hash) VALUES (?, 'h')", email))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void roleCheckConstraintRejectsUnknownRole() {
        assertThatThrownBy(() -> jdbc.update(
                "INSERT INTO users(email, password_hash, role) VALUES ('role@x.com','h','WIZARD')"))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void updatedAtTriggerBumpsTimestampOnUpdate() {
        jdbc.update("INSERT INTO users(email, password_hash) VALUES ('trig@x.com','h')");
        OffsetDateTime before = jdbc.queryForObject(
                "SELECT updated_at FROM users WHERE email='trig@x.com'", OffsetDateTime.class);
        jdbc.update("UPDATE users SET full_name='Changed' WHERE email='trig@x.com'");
        OffsetDateTime after = jdbc.queryForObject(
                "SELECT updated_at FROM users WHERE email='trig@x.com'", OffsetDateTime.class);
        assertThat(after).isAfter(before);
    }
}
