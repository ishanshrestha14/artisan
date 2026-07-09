package com.artisan.crust.schema;

import com.artisan.crust.AbstractIntegrationTest;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class OrdersSchemaTest extends AbstractIntegrationTest {

    @Autowired
    JdbcTemplate jdbc;

    /**
     * These tests INSERT via raw JDBC (no transactional rollback), so they must clean up
     * or they pollute later test classes that share the singleton Postgres container —
     * e.g. leftover products block CategoryApiTest's categories.deleteAll() via the
     * fk_products_category RESTRICT constraint. Delete in FK-dependency order.
     */
    @AfterEach
    void cleanup() {
        jdbc.update("DELETE FROM order_items");
        jdbc.update("DELETE FROM orders");
        jdbc.update("DELETE FROM products");
        jdbc.update("DELETE FROM categories");
        jdbc.update("DELETE FROM users");
    }

    private long insertUser(String email) {
        return jdbc.queryForObject(
                "INSERT INTO users(email, password_hash) VALUES (?, 'x') RETURNING id",
                Long.class, email);
    }

    private long insertOrder(long userId) {
        return jdbc.queryForObject(
                "INSERT INTO orders(user_id, subtotal, total_amount) VALUES (?, 100.00, 100.00) RETURNING id",
                Long.class, userId);
    }

    @Test
    void orderTablesExist() {
        List<String> tables = jdbc.queryForList(
                "SELECT table_name FROM information_schema.tables WHERE table_schema='public'",
                String.class);
        assertThat(tables).contains("orders", "order_items");
    }

    @Test
    void statusAndPaymentStatusDefaultAndCurrencyDefault() {
        long order = insertOrder(insertUser("a@t.local"));
        assertThat(jdbc.queryForObject("SELECT status FROM orders WHERE id=?", String.class, order))
                .isEqualTo("PENDING");
        assertThat(jdbc.queryForObject("SELECT payment_status FROM orders WHERE id=?", String.class, order))
                .isEqualTo("UNPAID");
        assertThat(jdbc.queryForObject("SELECT currency FROM orders WHERE id=?", String.class, order))
                .isEqualTo("NPR");
    }

    @Test
    void statusCheckConstraintRejectsUnknownValue() {
        long user = insertUser("b@t.local");
        assertThatThrownBy(() -> jdbc.update(
                "INSERT INTO orders(user_id, subtotal, total_amount, status) VALUES (?,1,1,'BOGUS')", user))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void deletingOrderCascadesItemsButProductIsRestricted() {
        long user = insertUser("c@t.local");
        long cat = jdbc.queryForObject(
                "INSERT INTO categories(name, slug) VALUES ('C','c-ord') RETURNING id", Long.class);
        long product = jdbc.queryForObject(
                "INSERT INTO products(name, slug, price, category_id) VALUES ('P','p-ord',10,?) RETURNING id",
                Long.class, cat);
        long order = insertOrder(user);
        jdbc.update("INSERT INTO order_items(order_id, product_id, product_name, unit_price, quantity) "
                + "VALUES (?,?,'P',10.00,2)", order, product);

        // product delete is RESTRICTed while referenced
        assertThatThrownBy(() -> jdbc.update("DELETE FROM products WHERE id=?", product))
                .isInstanceOf(DataIntegrityViolationException.class);

        // deleting the order cascades its items
        jdbc.update("DELETE FROM orders WHERE id=?", order);
        Integer remaining = jdbc.queryForObject(
                "SELECT count(*) FROM order_items WHERE order_id=?", Integer.class, order);
        assertThat(remaining).isZero();
    }

    @Test
    void quantityMustBePositive() {
        long user = insertUser("d@t.local");
        long cat = jdbc.queryForObject(
                "INSERT INTO categories(name, slug) VALUES ('C','c-q') RETURNING id", Long.class);
        long product = jdbc.queryForObject(
                "INSERT INTO products(name, slug, price, category_id) VALUES ('P','p-q',10,?) RETURNING id",
                Long.class, cat);
        long order = insertOrder(user);
        assertThatThrownBy(() -> jdbc.update(
                "INSERT INTO order_items(order_id, product_id, product_name, unit_price, quantity) "
                        + "VALUES (?,?,'P',10.00,0)", order, product))
                .isInstanceOf(DataIntegrityViolationException.class);
    }
}
