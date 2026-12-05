package com.rnc.catalogservice.configuration;

import com.rnc.catalogservice.application.model.CategoryInput;
import com.rnc.catalogservice.application.model.Page;
import com.rnc.catalogservice.application.model.PageRequest;
import com.rnc.catalogservice.application.model.ProductCriteria;
import com.rnc.catalogservice.application.model.ProductInput;
import com.rnc.catalogservice.application.model.ProductSearch;
import com.rnc.catalogservice.application.model.PublishedProduct;
import com.rnc.catalogservice.application.port.in.CatalogAdmin;
import com.rnc.catalogservice.application.port.in.CatalogBrowse;
import com.rnc.catalogservice.application.service.CatalogService;
import com.rnc.catalogservice.domain.Category;
import com.rnc.catalogservice.domain.Product;
import com.rnc.catalogservice.domain.Status;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

final class TransactionalCatalog implements CatalogBrowse, CatalogAdmin {
    private final CatalogService delegate;
    private final TransactionTemplate read;
    private final TransactionTemplate write;

    TransactionalCatalog(CatalogService delegate, PlatformTransactionManager transactions, int readTimeout, int writeTimeout) {
        if (readTimeout <= 0 || writeTimeout <= 0) throw new IllegalArgumentException("Transaction timeouts must be positive");
        this.delegate = delegate;
        read = new TransactionTemplate(transactions);
        read.setReadOnly(true);
        read.setIsolationLevel(TransactionDefinition.ISOLATION_REPEATABLE_READ);
        read.setTimeout(readTimeout);
        write = new TransactionTemplate(transactions);
        write.setIsolationLevel(TransactionDefinition.ISOLATION_READ_COMMITTED);
        write.setTimeout(writeTimeout);
    }

    @Override public Product createProduct(ProductInput input) { return write.execute(status -> delegate.createProduct(input)); }
    @Override public Product replaceProduct(long id, long version, ProductInput input) { return write.execute(status -> delegate.replaceProduct(id, version, input)); }
    @Override public Product changeProductStatus(long id, long version, Status next) { return write.execute(status -> delegate.changeProductStatus(id, version, next)); }
    @Override public Product getProduct(long id) { return read.execute(status -> delegate.getProduct(id)); }
    @Override public PublishedProduct getPublishedProduct(long id) { return read.execute(status -> delegate.getPublishedProduct(id)); }
    @Override public Page<PublishedProduct> browseProducts(ProductSearch search) { return read.execute(status -> delegate.browseProducts(search)); }
    @Override public Page<Product> findProducts(ProductCriteria criteria) { return read.execute(status -> delegate.findProducts(criteria)); }
    @Override public Category createCategory(CategoryInput input) { return write.execute(status -> delegate.createCategory(input)); }
    @Override public Category replaceCategory(long id, long version, CategoryInput input) { return write.execute(status -> delegate.replaceCategory(id, version, input)); }
    @Override public Category getCategory(long id) { return read.execute(status -> delegate.getCategory(id)); }
    @Override public Page<Category> browseCategories(PageRequest page) { return read.execute(status -> delegate.browseCategories(page)); }
}
