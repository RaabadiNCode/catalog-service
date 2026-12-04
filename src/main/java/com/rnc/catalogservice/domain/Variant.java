package com.rnc.catalogservice.domain;

import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

public record Variant(String sku, String name, Map<String, String> options, Money price, boolean active) {
    public Variant {
        sku = canonicalSku(sku);
        name = Text.required("variant.name", name, 160);
        if (options == null || options.size() > 5) {
            throw new InvalidCatalogException("variant.options", "Must contain at most five option axes");
        }
        Map<String, String> normalized = new LinkedHashMap<>();
        for (var entry : options.entrySet()) {
            String key = Text.required("variant.options", entry.getKey(), 32).toLowerCase(Locale.ROOT);
            if (!key.matches("[a-z][a-z0-9-]{0,31}") || normalized.containsKey(key)) {
                throw new InvalidCatalogException("variant.options", "Option axes must be unique short kebab-case names");
            }
            normalized.put(key, Text.required("variant.options", entry.getValue(), 100));
        }
        options = Map.copyOf(normalized);
        if (price == null) throw new InvalidCatalogException("variant.price", "Price is required");
    }

    public static String canonicalSku(String value) {
        String sku = Text.required("variant.sku", value, 64);
        if (!sku.matches("[A-Za-z0-9][A-Za-z0-9._-]{0,63}")) {
            throw new InvalidCatalogException("variant.sku", "Must contain only letters, digits, dot, underscore or hyphen");
        }
        return sku.toUpperCase(Locale.ROOT);
    }

    Map<String, String> optionIdentity() {
        Map<String, String> identity = new LinkedHashMap<>();
        options.forEach((key, value) -> identity.put(key, value.toLowerCase(Locale.ROOT)));
        return Map.copyOf(identity);
    }
}
