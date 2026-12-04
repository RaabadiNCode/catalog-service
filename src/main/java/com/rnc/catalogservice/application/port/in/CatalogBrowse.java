package com.rnc.catalogservice.application.port.in;

import com.rnc.catalogservice.application.model.Page;
import com.rnc.catalogservice.application.model.PageRequest;
import com.rnc.catalogservice.application.model.ProductSearch;
import com.rnc.catalogservice.application.model.PublishedProduct;
import com.rnc.catalogservice.domain.Category;

public interface CatalogBrowse {
    Page<PublishedProduct> browseProducts(ProductSearch search);
    PublishedProduct getPublishedProduct(long id);
    Page<Category> browseCategories(PageRequest page);
}
