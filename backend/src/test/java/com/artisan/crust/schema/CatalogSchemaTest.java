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

class CatalogSchemaTest extends AbstractIntegrationTest {

    @Autowired
    JdbcTemplate jdbc;

    /**
     * These tests INSERT via raw JDBC (no transactional rollback) and some leave rows
     * behind; clean up so they don't pollute later classes sharing the singleton
     * Postgres container. Delete in FK-dependency order.
     */
    @AfterEach
    void cleanup() {
        jdbc.update("DELETE FROM order_items");
        jdbc.update("DELETE FROM orders");
        jdbc.update("DELETE FROM product_images");
        jdbc.update("DELETE FROM products");
        jdbc.update("DELETE FROM categories");
        jdbc.update("DELETE FROM users");
    }

    private long insertCategory(String slug) {
        return jdbc.queryForObject(
                "INSERT INTO categories(name, slug) VALUES ('Cat', ?) RETURNING id",
                Long.class, slug);
    }

    private long insertProduct(long categoryId, String slug) {
        return jdbc.queryForObject(
                "INSERT INTO products(name, slug, price, category_id) " +
                        "VALUES ('P', ?, 100.00, ?) RETURNING id",
                Long.class, slug, categoryId);
    }

    @Test
    void catalogTablesExist() {
        List<String> tables = jdbc.queryForList(
                "SELECT table_name FROM information_schema.tables WHERE table_schema='public'",
                String.class);
        assertThat(tables).contains("categories", "products", "product_images");
    }

    @Test
    void productPriceCannotBeNegative() {
        long cat = insertCategory("neg-price");
        assertThatThrownBy(() -> jdbc.update(
                "INSERT INTO products(name, slug, price, category_id) VALUES ('P','p-neg',-1,?)", cat))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void currencyDefaultsToNpr() {
        long cat = insertCategory("cur-default");
        long product = insertProduct(cat, "p-cur");
        String currency = jdbc.queryForObject(
                "SELECT currency FROM products WHERE id=?", String.class, product);
        assertThat(currency).isEqualTo("NPR");
    }

    @Test
    void deletingCategoryWithProductsIsRestricted() {
        long cat = insertCategory("restrict");
        insertProduct(cat, "p-restrict");
        assertThatThrownBy(() -> jdbc.update("DELETE FROM categories WHERE id=?", cat))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void deletingProductCascadesImages() {
        long cat = insertCategory("cascade");
        long product = insertProduct(cat, "p-cascade");
        jdbc.update("INSERT INTO product_images(product_id, url) VALUES (?, 'https://r2/x.jpg')", product);

        jdbc.update("DELETE FROM products WHERE id=?", product);

        Integer remaining = jdbc.queryForObject(
                "SELECT count(*) FROM product_images WHERE product_id=?", Integer.class, product);
        assertThat(remaining).isZero();
    }

    @Test
    void atMostOnePrimaryImagePerProduct() {
        long cat = insertCategory("primary");
        long product = insertProduct(cat, "p-primary");
        jdbc.update("INSERT INTO product_images(product_id, url, is_primary) VALUES (?, 'a', true)", product);
        assertThatThrownBy(() -> jdbc.update(
                "INSERT INTO product_images(product_id, url, is_primary) VALUES (?, 'b', true)", product))
                .isInstanceOf(DataIntegrityViolationException.class);
    }
}
