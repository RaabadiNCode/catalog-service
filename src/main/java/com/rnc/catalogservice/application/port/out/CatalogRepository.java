package com.rnc.catalogservice.application.port.out;

import com.rnc.catalogservice.application.model.Page;
import com.rnc.catalogservice.application.model.PageRequest;
import com.rnc.catalogservice.application.model.ProductCriteria;
import com.rnc.catalogservice.application.model.ProductSearch;
import com.rnc.catalogservice.domain.Category;
import com.rnc.catalogservice.domain.Product;
import java.util.Optional;

public interface CatalogRepository {
    // Each write is atomic. Enforce global SKU ownership/name uniqueness and
    // increment versions only when expectedVersion matches the persisted row.
    Product createProduct(Product product);
    Product updateProduct(Product product, long expectedVersion);
    Optional<Product> findProduct(long id);
    // Public queries search/sort only published products and active variants.
    Page<Product> findPublishedProducts(ProductSearch search);
    Page<Product> findProducts(ProductCriteria criteria);
    Category createCategory(Category category);
    Category updateCategory(Category category, long expectedVersion);
    Optional<Category> findCategory(long id);
    Page<Category> findCategories(PageRequest page);
}
