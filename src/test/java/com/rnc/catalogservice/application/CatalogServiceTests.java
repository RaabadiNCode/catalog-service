package com.rnc.catalogservice.application;

import com.rnc.catalogservice.application.model.CategoryInput;
import com.rnc.catalogservice.application.model.Page;
import com.rnc.catalogservice.application.model.PageRequest;
import com.rnc.catalogservice.application.model.ProductCriteria;
import com.rnc.catalogservice.application.model.ProductInput;
import com.rnc.catalogservice.application.model.ProductSearch;
import com.rnc.catalogservice.application.model.PublishedProduct;
import com.rnc.catalogservice.application.model.Sort;
import com.rnc.catalogservice.application.port.out.CatalogRepository;
import com.rnc.catalogservice.application.service.CatalogService;
import com.rnc.catalogservice.domain.Category;
import com.rnc.catalogservice.domain.InvalidCatalogException;
import com.rnc.catalogservice.domain.Money;
import com.rnc.catalogservice.domain.Product;
import com.rnc.catalogservice.domain.Status;
import com.rnc.catalogservice.domain.Variant;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.junit.jupiter.api.Assertions.*;

class CatalogServiceTests {
    private static final Instant NOW = Instant.parse("2026-12-04T00:00:00Z");
    private RepositoryStub repository;
    private CatalogService service;

    @BeforeEach
    void start() {
        repository = new RepositoryStub();
        repository.categories.put(1L, new Category(1L, "Clothing", "", 0, NOW, NOW));
        service = new CatalogService(repository, Clock.fixed(NOW.plusSeconds(1), ZoneOffset.UTC), "INR");
    }

    private Variant variant(String sku, String size, String price, boolean active) {
        return new Variant(sku, size, Map.of("size", size), new Money(new BigDecimal(price), "INR"), active);
    }

    private ProductInput input(List<Variant> variants) {
        return new ProductInput("Shirt", "Cotton", 1L, variants, null);
    }

    private Product create() {
        return service.createProduct(input(List.of(variant("M", "M", "100", true))));
    }

    @Test
    void createsOnlyDraftsWithSeparateVariantPricesAndDeterministicTime() {
        Product result = service.createProduct(input(List.of(variant("M", "M", "100", true), variant("L", "L", "120", true))));
        assertEquals(Status.DRAFT, result.status());
        assertEquals(2, result.variants().size());
        assertEquals(NOW.plusSeconds(1), result.createdAt());
        assertEquals(result.createdAt(), result.updatedAt());
        assertEquals("INR", result.variants().getFirst().price().currency());
    }

    @Test
    void refusesNonStoreCurrencyWithoutRelabelingOrWriting() {
        Variant dollars = new Variant("USD", "Medium", Map.of("size", "M"), new Money(BigDecimal.TEN, "USD"), true);
        assertThrows(InvalidCatalogException.class, () -> service.createProduct(input(List.of(dollars))));
        assertEquals(0, repository.productWrites);
        assertEquals(0, repository.categoryReads);
        assertEquals("USD", dollars.price().currency());
    }

    @Test
    void requiresAServiceOwnedCategoryBeforeCreatingProduct() {
        repository.categories.clear();
        CatalogNotFoundException error = assertThrows(CatalogNotFoundException.class, this::create);
        assertEquals(CatalogNotFoundException.Kind.CATEGORY, error.kind());
        assertEquals(0, repository.productWrites);
    }

    @Test
    void shopperReadsHideDraftsArchivesAndInactiveVariantPrices() {
        Product draft = create();
        assertThrows(CatalogNotFoundException.class, () -> service.getPublishedProduct(draft.id()));
        Product expanded = service.replaceProduct(draft.id(), 0,
                input(List.of(variant("M", "M", "100", true), variant("L", "L", "1", false))));
        Product published = service.changeProductStatus(draft.id(), expanded.version(), Status.PUBLISHED);
        PublishedProduct view = service.getPublishedProduct(draft.id());
        assertEquals(List.of("M"), view.variants().stream().map(Variant::sku).toList());
        assertEquals(new BigDecimal("100.00"), view.priceFrom().amount());
        ProductSearch search = new ProductSearch(new PageRequest(0, 20), "shirt", null, Sort.PRICE_ASC);
        assertEquals(1, service.browseProducts(search).items().size());
        assertTrue(repository.usedPublishedQuery);
        assertEquals(search, repository.lastPublishedSearch);
        assertEquals(2, service.getProduct(draft.id()).variants().size());
        service.changeProductStatus(draft.id(), published.version(), Status.ARCHIVED);
        assertThrows(CatalogNotFoundException.class, () -> service.getPublishedProduct(draft.id()));
        assertThrows(CatalogNotFoundException.class, () -> service.getPublishedProduct(999));
    }

    @Test
    void staleClientVersionCannotWriteAndAdapterRaceFailureIsNotRetried() {
        Product product = create();
        assertThrows(StaleVersionException.class, () -> service.replaceProduct(product.id(), 9, input(product.variants())));
        assertEquals(1, repository.productWrites);
        repository.failUpdate = true;
        assertThrows(StaleVersionException.class, () -> service.replaceProduct(product.id(), 0, input(product.variants())));
        assertEquals(2, repository.productWrites);
        assertEquals(product, repository.products.get(product.id()));
    }

    @Test
    void duplicateSkuFailurePropagatesInsteadOfReturningFalseSuccess() {
        repository.failCreate = true;
        CatalogConflictException error = assertThrows(CatalogConflictException.class, this::create);
        assertEquals(CatalogConflictException.Kind.SKU, error.kind());
        assertTrue(repository.products.isEmpty());
    }

    @Test
    void repeatedStatusDoesNotInventNewTimestampOrWrite() {
        Product product = create();
        assertSame(product, service.changeProductStatus(product.id(), 0, Status.DRAFT));
        assertEquals(1, repository.productWrites);
    }

    @Test
    void categoryUpdatesPreserveIdentityAndUseExpectedVersion() {
        Category category = service.replaceCategory(1, 0, new CategoryInput(" Apparel ", " New "));
        assertEquals(1L, category.id());
        assertEquals(1, category.version());
        assertEquals("apparel", category.nameKey());
        assertEquals(NOW, category.createdAt());
        assertThrows(StaleVersionException.class, () -> service.replaceCategory(1, 0, new CategoryInput("Other", "")));
    }

    @Test
    void staffQueryKeepsFiltersAndCanonicalizesExactSku() {
        ProductCriteria criteria = new ProductCriteria(new ProductSearch(new PageRequest(0, 10), " Shirt ", 1L, null),
                Status.DRAFT, " shirt-m ");
        service.findProducts(criteria);
        assertSame(criteria, repository.lastStaffCriteria);
        assertEquals("SHIRT-M", criteria.sku());
        assertEquals(Sort.NAME_ASC, criteria.search().sort());
    }

    @ParameterizedTest
    @ValueSource(ints = {-1, 0, 101})
    void rejectsUnboundedPageSizes(int size) {
        assertThrows(InvalidCatalogException.class, () -> new PageRequest(0, size));
    }

    @Test
    void searchIsBoundedAndTokenizedAsLiteralValues() {
        ProductSearch search = new ProductSearch(new PageRequest(0, 20), " Cotton   M%_ ", null, null);
        assertEquals(List.of("cotton", "m%_"), search.terms());
        assertEquals(List.of("cotton", "m"), new ProductSearch(search.page(), "cotton\u2003M", null, null).terms());
        assertThrows(UnsupportedOperationException.class, () -> search.terms().set(0, "changed"));
        assertThrows(InvalidCatalogException.class, () -> new ProductSearch(search.page(), "x".repeat(101), null, null));
        assertThrows(InvalidCatalogException.class, () -> new ProductSearch(search.page(), "a ".repeat(11), null, null));
        assertThrows(InvalidCatalogException.class, () -> new ProductSearch(search.page(), "bad\u0000", null, null));
        assertEquals(214748364700L, new PageRequest(Integer.MAX_VALUE, 100).offset());
    }

    // Test-only port implementation. It does not prove database atomicity or replace a production adapter.
    private static class RepositoryStub implements CatalogRepository {
        final Map<Long, Product> products = new HashMap<>();
        final Map<Long, Category> categories = new HashMap<>();
        int productWrites;
        int categoryReads;
        boolean failUpdate;
        boolean failCreate;
        boolean usedPublishedQuery;
        ProductSearch lastPublishedSearch;
        ProductCriteria lastStaffCriteria;

        @Override public Product createProduct(Product product) {
            productWrites++;
            if (failCreate) throw new CatalogConflictException(CatalogConflictException.Kind.SKU);
            Product saved = copy(product, (long) products.size() + 1, 0);
            products.put(saved.id(), saved);
            return saved;
        }
        @Override public Product updateProduct(Product product, long expectedVersion) {
            productWrites++;
            if (failUpdate || products.get(product.id()).version() != expectedVersion) throw new StaleVersionException();
            Product saved = copy(product, product.id(), expectedVersion + 1);
            products.put(saved.id(), saved);
            return saved;
        }
        @Override public Optional<Product> findProduct(long id) { return Optional.ofNullable(products.get(id)); }
        @Override public Page<Product> findPublishedProducts(ProductSearch search) {
            usedPublishedQuery = true;
            lastPublishedSearch = search;
            List<Product> found = products.values().stream().filter(p -> p.status() == Status.PUBLISHED).toList();
            return new Page<>(found, search.page(), found.size());
        }
        @Override public Page<Product> findProducts(ProductCriteria criteria) {
            lastStaffCriteria = criteria;
            return new Page<>(List.of(), criteria.search().page(), 0);
        }
        @Override public Category createCategory(Category category) {
            Category saved = new Category((long) categories.size() + 1, category.name(), category.description(), 0,
                    category.createdAt(), category.updatedAt());
            categories.put(saved.id(), saved);
            return saved;
        }
        @Override public Category updateCategory(Category category, long expectedVersion) {
            Category saved = new Category(category.id(), category.name(), category.description(), expectedVersion + 1,
                    category.createdAt(), category.updatedAt());
            categories.put(saved.id(), saved);
            return saved;
        }
        @Override public Optional<Category> findCategory(long id) { categoryReads++; return Optional.ofNullable(categories.get(id)); }
        @Override public Page<Category> findCategories(PageRequest page) { return new Page<>(List.copyOf(categories.values()), page, categories.size()); }

        private Product copy(Product product, Long id, long version) {
            return new Product(id, product.name(), product.description(), product.categoryId(), product.variants(), product.image(),
                    product.status(), version, product.createdAt(), product.updatedAt());
        }
    }
}
