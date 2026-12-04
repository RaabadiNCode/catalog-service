package com.rnc.catalogservice.application.port.in;

import com.rnc.catalogservice.application.model.CategoryInput;
import com.rnc.catalogservice.application.model.Page;
import com.rnc.catalogservice.application.model.PageRequest;
import com.rnc.catalogservice.application.model.ProductCriteria;
import com.rnc.catalogservice.application.model.ProductInput;
import com.rnc.catalogservice.domain.Category;
import com.rnc.catalogservice.domain.Product;
import com.rnc.catalogservice.domain.Status;

public interface CatalogAdmin {
    Product createProduct(ProductInput input);
    Product replaceProduct(long id, long expectedVersion, ProductInput input);
    Product changeProductStatus(long id, long expectedVersion, Status status);
    Product getProduct(long id);
    Page<Product> findProducts(ProductCriteria criteria);
    Category createCategory(CategoryInput input);
    Category replaceCategory(long id, long expectedVersion, CategoryInput input);
    Category getCategory(long id);
    Page<Category> browseCategories(PageRequest page);
}
