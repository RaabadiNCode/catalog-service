package com.rnc.catalogservice.domain;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.junit.jupiter.api.Assertions.*;

class CatalogDomainTests {
    private static final Instant NOW = Instant.parse("2026-12-04T00:00:00Z");

    private Variant variant(String sku, String size, String amount, boolean active) {
        return new Variant(sku, "Black / " + size, Map.of("color", "Black", "size", size),
                new Money(new BigDecimal(amount), "INR"), active);
    }

    private Product draft(List<Variant> variants) {
        return new Product(null, " Shirt ", " Cotton ", 1L, variants, null, Status.DRAFT, 0, NOW, NOW);
    }

    @ParameterizedTest
    @ValueSource(strings = {"0", "-1", "0.001", "1499.999", "1000000000000000", "1E-100000"})
    void rejectsUnrepresentableOrNonpositiveMoney(String value) {
        assertThrows(InvalidCatalogException.class, () -> new Money(new BigDecimal(value), "INR"));
    }

    @Test
    void moneyKeepsValueAndCurrencyWithoutConversion() {
        assertEquals(new BigDecimal("1499.00"), new Money(new BigDecimal("1499.0000"), "INR").amount());
        assertEquals(new BigDecimal("10.12"), new Money(new BigDecimal("10.12"), "USD").amount());
        assertEquals(new BigDecimal("100"), new Money(new BigDecimal("100"), "JPY").amount());
        assertThrows(InvalidCatalogException.class, () -> new Money(BigDecimal.ONE, "XXX"));
        assertThrows(InvalidCatalogException.class, () -> new Money(BigDecimal.ONE, "inr"));
        assertThrows(InvalidCatalogException.class, () -> new Money(null, "INR"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"", " ", "bad sku", "-leading", "bad/sku", "control\u0000", "skuß"})
    void rejectsInvalidSku(String sku) {
        assertThrows(InvalidCatalogException.class, () -> variant(sku, "M", "10", true));
    }

    @Test
    void variantDefensivelyCopiesAndNormalizesOptions() {
        Map<String, String> options = new HashMap<>();
        options.put(" Size ", " M ");
        Variant variant = new Variant(" shirt-m ", " Medium ", options, new Money(BigDecimal.TEN, "INR"), true);
        options.put("Size", "L");
        assertEquals("SHIRT-M", variant.sku());
        assertEquals(Map.of("size", "M"), variant.options());
        assertThrows(UnsupportedOperationException.class, () -> variant.options().put("color", "Red"));
    }

    @Test
    void rejectsDuplicateOrInvalidOptionAxes() {
        assertThrows(InvalidCatalogException.class, () -> new Variant("SKU", "Name", Map.of("Size", "M", "size", "L"),
                new Money(BigDecimal.TEN, "INR"), true));
        assertThrows(InvalidCatalogException.class, () -> new Variant("SKU", "Name", Map.of("bad axis", "M"),
                new Money(BigDecimal.TEN, "INR"), true));
        assertThrows(InvalidCatalogException.class, () -> new Variant("SKU", "Name", Map.of("size", " "),
                new Money(BigDecimal.TEN, "INR"), true));
    }

    @Test
    void productRequiresUniqueSkuCombinationAxesAndCurrency() {
        Variant medium = variant("M", "M", "10", true);
        assertThrows(InvalidCatalogException.class, () -> draft(List.of(medium, variant("m", "L", "20", true))));
        assertThrows(InvalidCatalogException.class, () -> draft(List.of(medium, variant("OTHER", "m", "20", true))));
        Variant otherAxes = new Variant("OTHER", "Red", Map.of("color", "Red"), new Money(BigDecimal.TEN, "INR"), true);
        assertThrows(InvalidCatalogException.class, () -> draft(List.of(medium, otherAxes)));
        Variant otherCurrency = new Variant("OTHER", "Black / L", Map.of("color", "Black", "size", "L"),
                new Money(BigDecimal.TEN, "USD"), true);
        assertThrows(InvalidCatalogException.class, () -> draft(List.of(medium, otherCurrency)));
        assertThrows(InvalidCatalogException.class, () -> draft(List.of()));
    }

    @Test
    void productsKeepImmutableVariantCollections() {
        var source = new ArrayList<>(List.of(variant("M", "M", "10", true)));
        Product product = draft(source);
        source.clear();
        assertEquals(1, product.variants().size());
        assertThrows(UnsupportedOperationException.class, () -> product.variants().clear());
        assertEquals("Shirt", product.name());
    }

    @Test
    void publishedProductNeedsAnActiveVariantAndArchiveMustRestoreBeforePublishing() {
        Product inactive = draft(List.of(variant("M", "M", "10", false)));
        assertThrows(InvalidStatusChangeException.class, () -> inactive.changeStatus(Status.PUBLISHED, NOW));
        Product product = draft(List.of(variant("M", "M", "10", true)));
        Product published = product.changeStatus(Status.PUBLISHED, NOW.plusSeconds(1));
        assertSame(published, published.changeStatus(Status.PUBLISHED, NOW.plusSeconds(2)));
        Product archived = published.changeStatus(Status.ARCHIVED, NOW.plusSeconds(2));
        assertThrows(InvalidStatusChangeException.class, () -> archived.changeStatus(Status.PUBLISHED, NOW));
        assertEquals(Status.PUBLISHED, archived.changeStatus(Status.DRAFT, NOW)
                .changeStatus(Status.PUBLISHED, NOW).status());
    }

    @Test
    void replacementRetainsExistingSkuAndOptionsButCanDeactivateAndAddVariants() {
        Product product = draft(List.of(variant("M", "M", "10", true)));
        assertThrows(InvalidCatalogException.class, () -> product.replace("Name", "", 1L,
                List.of(variant("OTHER", "L", "10", true)), null, NOW));
        assertThrows(InvalidCatalogException.class, () -> product.replace("Name", "", 1L,
                List.of(variant("M", "L", "10", true)), null, NOW));
        Product updated = product.replace("Name", "", 1L,
                List.of(variant("M", "M", "12", false), variant("L", "L", "15", true)), null, NOW);
        assertEquals(2, updated.variants().size());
        assertFalse(updated.variants().getFirst().active());
    }

    @ParameterizedTest
    @ValueSource(strings = {"http://example.test/image.jpg", "https://user:secret@example.test/image.jpg",
            "https://example.test/image.jpg?token=value", "https://example.test/image.jpg#fragment", "file:///image.jpg"})
    void rejectsNonstableImageUrlsWithoutFetchingThem(String url) {
        assertThrows(InvalidCatalogException.class, () -> new Image(url, "Image"));
    }

    @Test
    void validCategoryAndImageHaveBoundedPlainMetadata() {
        assertEquals("clothing", new Category(null, " Clothing ", null, 0, NOW, NOW).nameKey());
        assertEquals("Image", new Image("https://example.test/image.jpg", " Image ").alt());
        assertThrows(InvalidCatalogException.class, () -> new Category(null, " ", "", 0, NOW, NOW));
        assertThrows(InvalidCatalogException.class, () -> draft(List.of(variant("M", "M", "10", true)))
                .replace("Name\u0000", "", 1L, List.of(variant("M", "M", "10", true)), null, NOW));
    }
}
