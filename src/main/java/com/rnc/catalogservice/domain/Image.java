package com.rnc.catalogservice.domain;

import java.net.URI;

public record Image(String url, String alt) {
    public Image {
        url = Text.required("image.url", url, 2048);
        alt = Text.required("image.alt", alt, 160);
        try {
            URI uri = URI.create(url);
            if (!"https".equalsIgnoreCase(uri.getScheme()) || uri.getHost() == null
                    || uri.getUserInfo() != null || uri.getRawQuery() != null || uri.getRawFragment() != null) {
                throw new IllegalArgumentException();
            }
        } catch (IllegalArgumentException error) {
            throw new InvalidCatalogException("image.url", "Must be a stable HTTPS URL without credentials, query or fragment");
        }
    }
}
