package com.rnc.catalogservice.domain;

final class Text {
    private Text() { }

    static String required(String field, String value, int maximum) {
        if (value == null || value.isBlank()) throw new InvalidCatalogException(field, "Must not be blank");
        return bounded(field, value, maximum).strip();
    }

    static String optional(String field, String value, int maximum) {
        return value == null ? "" : bounded(field, value, maximum).strip();
    }

    private static String bounded(String field, String value, int maximum) {
        if (value.length() > maximum) throw new InvalidCatalogException(field, "Value is too long");
        if (value.codePoints().anyMatch(Character::isISOControl)) {
            throw new InvalidCatalogException(field, "Control characters are not allowed");
        }
        return value;
    }
}
