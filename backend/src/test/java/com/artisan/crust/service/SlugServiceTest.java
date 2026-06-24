package com.artisan.crust.service;

import org.junit.jupiter.api.Test;

import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

class SlugServiceTest {

    private final SlugService service = new SlugService();

    @Test
    void slugifyLowercasesAndHyphenates() {
        assertThat(service.slugify("Chocolate Cake")).isEqualTo("chocolate-cake");
    }

    @Test
    void slugifyStripsPunctuationAndCollapsesDashes() {
        assertThat(service.slugify("  Crème Brûlée!! (Special)  ")).isEqualTo("creme-brulee-special");
    }

    @Test
    void slugifyFallsBackForEmptyResult() {
        assertThat(service.slugify("!!!")).isEqualTo("item");
    }

    @Test
    void generateUniqueReturnsBaseWhenFree() {
        assertThat(service.generateUnique("Chocolate Cake", s -> false)).isEqualTo("chocolate-cake");
    }

    @Test
    void generateUniqueSuffixesOnCollision() {
        Set<String> taken = Set.of("chocolate-cake", "chocolate-cake-1");
        assertThat(service.generateUnique("Chocolate Cake", taken::contains)).isEqualTo("chocolate-cake-2");
    }
}
