package com.artisan.crust.service;

import org.springframework.stereotype.Service;

import java.text.Normalizer;
import java.util.function.Predicate;
import java.util.regex.Pattern;

@Service
public class SlugService {

    private static final Pattern NON_LATIN = Pattern.compile("[^a-z0-9]+");
    private static final Pattern EDGE_DASHES = Pattern.compile("(^-+)|(-+$)");

    public String slugify(String name) {
        if (name == null) {
            return "item";
        }
        String normalized = Normalizer.normalize(name, Normalizer.Form.NFD)
                .replaceAll("\\p{M}+", "");           // strip accents
        String slug = NON_LATIN.matcher(normalized.toLowerCase()).replaceAll("-");
        slug = EDGE_DASHES.matcher(slug).replaceAll("");
        return slug.isEmpty() ? "item" : slug;
    }

    public String generateUnique(String name, Predicate<String> slugExists) {
        String base = slugify(name);
        if (!slugExists.test(base)) {
            return base;
        }
        int i = 1;
        while (slugExists.test(base + "-" + i)) {
            i++;
        }
        return base + "-" + i;
    }
}
