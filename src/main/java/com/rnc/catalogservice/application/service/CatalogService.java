package com.rnc.catalogservice.application.service;

import com.rnc.catalogservice.application.CatalogNotFoundException;
import com.rnc.catalogservice.application.StaleVersionException;
import com.rnc.catalogservice.application.model.CategoryInput;
import com.rnc.catalogservice.application.model.Page;
import com.rnc.catalogservice.application.model.PageRequest;
import com.rnc.catalogservice.application.model.ProductCriteria;
import com.rnc.catalogservice.application.model.ProductInput;
import com.rnc.catalogservice.application.model.ProductSearch;
import com.rnc.catalogservice.application.model.PublishedProduct;
import com.rnc.catalogservice.application.port.in.CatalogAdmin;
import com.rnc.catalogservice.application.port.in.CatalogBrowse;
import com.rnc.catalogservice.application.port.out.CatalogRepository;
import com.rnc.catalogservice.domain.Category;
import com.rnc.catalogservice.domain.InvalidCatalogException;
import com.rnc.catalogservice.domain.Money;
import com.rnc.catalogservice.domain.Product;
import com.rnc.catalogservice.domain.Status;
import com.rnc.catalogservice.domain.Variant;
import java.time.Clock;
import java.time.Instant;
import java.util.Comparator;
import java.util.Currency;
import java.util.Objects;

public final class CatalogService implements CatalogBrowse, CatalogAdmin {
    private final CatalogRepository repository;
    private final Clock clock;
    private final String storeCurrency;

    public CatalogService(CatalogRepository repository, Clock clock, String storeCurrency) {
        this.repository = Objects.requireNonNull(repository);
        this.clock = Objects.requireNonNull(clock);
        this.storeCurrency = Currency.getInstance(storeCurrency).getCurrencyCode();
        int scale = Currency.getInstance(storeCurrency).getDefaultFractionDigits();
        if (scale < 0 || scale > 4) throw new IllegalArgumentException("Unsupported store currency");
    }

    @Override
    public Product createProduct(ProductInput input) {
        Product product = draft(input);
        requireStoreCurrency(product);
        getCategory(product.categoryId());
        return repository.createProduct(product);
    }

    @Override
    public Product replaceProduct(long id, long expectedVersion, ProductInput input) {
        if (input == null) throw new InvalidCatalogException("product", "Product input is required");
        Product current = getProduct(id);
        requireVersion(current.version(), expectedVersion);
        Product replacement = current.replace(input.name(), input.description(), input.categoryId(),
                input.variants(), input.image(), clock.instant());
        requireStoreCurrency(replacement);
        getCategory(replacement.categoryId());
        return repository.updateProduct(replacement, expectedVersion);
    }

    @Override
    public Product changeProductStatus(long id, long expectedVersion, Status status) {
        Product current = getProduct(id);
        requireVersion(current.version(), expectedVersion);
        Product changed = current.changeStatus(status, clock.instant());
        if (changed == current) return current;
        requireStoreCurrency(changed);
        getCategory(changed.categoryId());
        return repository.updateProduct(changed, expectedVersion);
    }

    @Override
    public Product getProduct(long id) {
        requireId(id);
        return repository.findProduct(id).orElseThrow(() -> new CatalogNotFoundException(CatalogNotFoundException.Kind.PRODUCT));
    }

    @Override
    public PublishedProduct getPublishedProduct(long id) {
        return published(getProduct(id));
    }

    @Override
    public Page<PublishedProduct> browseProducts(ProductSearch search) {
        return repository.findPublishedProducts(Objects.requireNonNull(search))
                .map(this::published);
    }

    @Override
    public Page<Product> findProducts(ProductCriteria criteria) {
        return repository.findProducts(Objects.requireNonNull(criteria));
    }

    @Override
    public Category createCategory(CategoryInput input) {
        if (input == null) throw new InvalidCatalogException("category", "Category input is required");
        Instant now = clock.instant();
        return repository.createCategory(new Category(null, input.name(), input.description(), 0, now, now));
    }

    @Override
    public Category replaceCategory(long id, long expectedVersion, CategoryInput input) {
        if (input == null) throw new InvalidCatalogException("category", "Category input is required");
        Category current = getCategory(id);
        requireVersion(current.version(), expectedVersion);
        return repository.updateCategory(current.replace(input.name(), input.description(), clock.instant()), expectedVersion);
    }

    @Override
    public Category getCategory(long id) {
        requireId(id);
        return repository.findCategory(id).orElseThrow(() -> new CatalogNotFoundException(CatalogNotFoundException.Kind.CATEGORY));
    }

    @Override
    public Page<Category> browseCategories(PageRequest page) {
        return repository.findCategories(Objects.requireNonNull(page));
    }

    private Product draft(ProductInput input) {
        if (input == null) throw new InvalidCatalogException("product", "Product input is required");
        Instant now = clock.instant();
        return new Product(null, input.name(), input.description(), input.categoryId(), input.variants(),
                input.image(), Status.DRAFT, 0, now, now);
    }

    private PublishedProduct published(Product product) {
        if (product.status() != Status.PUBLISHED) throw new CatalogNotFoundException(CatalogNotFoundException.Kind.PRODUCT);
        var active = product.variants().stream().filter(Variant::active).toList();
        Money minimum = active.stream().map(Variant::price).min(Comparator.comparing(Money::amount)).orElseThrow();
        return new PublishedProduct(product.id(), product.name(), product.description(), product.categoryId(), active,
                minimum, product.image(), product.version(), product.createdAt(), product.updatedAt());
    }

    private void requireStoreCurrency(Product product) {
        if (product.variants().stream().anyMatch(variant -> !variant.price().currency().equals(storeCurrency))) {
            throw new InvalidCatalogException("price.currency", "Variant prices must use the configured store currency");
        }
    }

    private static void requireVersion(long actual, long expected) {
        if (expected < 0) throw new InvalidCatalogException("version", "Must be nonnegative");
        if (actual != expected) throw new StaleVersionException();
    }

    private static void requireId(long id) {
        if (id <= 0) throw new InvalidCatalogException("id", "Must be positive");
    }
}
