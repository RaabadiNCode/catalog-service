package com.rnc.catalogservice.adapter.persistence;

import com.rnc.catalogservice.application.CatalogConflictException;
import com.rnc.catalogservice.application.CatalogNotFoundException;
import com.rnc.catalogservice.application.StaleVersionException;
import com.rnc.catalogservice.application.model.CategoryInput;
import com.rnc.catalogservice.application.model.Page;
import com.rnc.catalogservice.application.model.PageRequest;
import com.rnc.catalogservice.application.model.ProductCriteria;
import com.rnc.catalogservice.application.model.ProductInput;
import com.rnc.catalogservice.application.model.ProductSearch;
import com.rnc.catalogservice.application.model.PublishedProduct;
import com.rnc.catalogservice.application.model.Sort;
import com.rnc.catalogservice.application.port.in.CatalogAdmin;
import com.rnc.catalogservice.application.port.in.CatalogBrowse;
import com.rnc.catalogservice.application.port.out.CatalogRepository;
import com.rnc.catalogservice.configuration.CatalogConfiguration;
import com.rnc.catalogservice.domain.Category;
import com.rnc.catalogservice.domain.Image;
import com.rnc.catalogservice.domain.Money;
import com.rnc.catalogservice.domain.Product;
import com.rnc.catalogservice.domain.Status;
import com.rnc.catalogservice.domain.Variant;
import jakarta.persistence.EntityManager;
import jakarta.persistence.EntityManagerFactory;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Proxy;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.concurrent.Callable;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.core.env.MapPropertySource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.orm.jpa.JpaTransactionManager;
import org.springframework.orm.jpa.LocalContainerEntityManagerFactoryBean;
import org.springframework.orm.jpa.SharedEntityManagerCreator;
import org.springframework.orm.jpa.vendor.HibernateJpaVendorAdapter;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import static org.junit.jupiter.api.Assertions.*;

@EnabledIfEnvironmentVariable(named = "CATALOG_TEST_DB_URL", matches = ".+")
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class CatalogPersistenceTests {
    private DriverManagerDataSource dataSource;
    private JdbcTemplate jdbc;
    private LocalContainerEntityManagerFactoryBean factory;
    private AnnotationConfigApplicationContext context;
    private JpaTransactionManager transactions;
    private CatalogAdmin admin;
    private CatalogBrowse browse;
    private Long category;
    private volatile CyclicBarrier updateGate;
    private volatile String gatedUpdate;
    private volatile CountDownLatch readPaused;
    private volatile CountDownLatch releaseRead;

    @BeforeAll
    void start() {
        dataSource = new DriverManagerDataSource(System.getenv("CATALOG_TEST_DB_URL"),
                System.getenv("CATALOG_TEST_DB_USER"), System.getenv("CATALOG_TEST_DB_PASSWORD"));
        Properties options = new Properties();
        options.setProperty("options", "-c statement_timeout=15000 -c lock_timeout=1000");
        dataSource.setConnectionProperties(options);
        jdbc = new JdbcTemplate(dataSource);
        requireDisposableDatabase();
        factory = new LocalContainerEntityManagerFactoryBean();
        factory.setDataSource(dataSource);
        factory.setPackagesToScan(ProductEntity.class.getPackageName());
        factory.setJpaVendorAdapter(new HibernateJpaVendorAdapter());
        factory.setJpaPropertyMap(Map.of("hibernate.hbm2ddl.auto", "create-drop"));
        factory.afterPropertiesSet();
        transactions = new JpaTransactionManager(factory.getObject());
        EntityManager shared = SharedEntityManagerCreator.createSharedEntityManager(factory.getObject());
        EntityManager gated = (EntityManager) Proxy.newProxyInstance(EntityManager.class.getClassLoader(),
                new Class<?>[]{EntityManager.class}, (proxy, method, args) -> {
                    // Both updates pass their actual database read/version checks before competing at SQL CAS.
                    if (method.getName().equals("createQuery") && args != null && args[0] instanceof String query
                            && updateGate != null && query.stripLeading().startsWith(gatedUpdate)) {
                        updateGate.await(5, TimeUnit.SECONDS);
                    }
                    if (method.getName().equals("createQuery") && args != null && args[0] instanceof String query
                            && readPaused != null && TransactionSynchronizationManager.isCurrentTransactionReadOnly()
                            && query.stripLeading().startsWith("select new")) {
                        readPaused.countDown();
                        assertTrue(releaseRead.await(10, TimeUnit.SECONDS));
                    }
                    try { return method.invoke(shared, args); }
                    catch (InvocationTargetException failure) { throw failure.getCause(); }
                });
        context = new AnnotationConfigApplicationContext();
        context.getEnvironment().getPropertySources().addFirst(new MapPropertySource("test-timeouts", Map.of(
                "catalog.transaction.read-timeout-seconds", "15", "catalog.transaction.write-timeout-seconds", "15")));
        context.registerBean(EntityManagerFactory.class, () -> factory.getObject(), definition -> definition.setDestroyMethodName(""));
        context.registerBean(PlatformTransactionManager.class, () -> transactions);
        context.registerBean("observedRepository", CatalogRepository.class, () -> new JpaCatalogRepository(gated),
                definition -> definition.setPrimary(true));
        context.register(CatalogConfiguration.class);
        context.refresh();
        admin = context.getBean(CatalogAdmin.class);
        browse = context.getBean(CatalogBrowse.class);
    }

    @BeforeEach
    void clean() {
        requireDisposableDatabase();
        jdbc.execute("truncate table variant_options, variants, products, categories restart identity cascade");
        category = admin.createCategory(new CategoryInput("Clothing", "Test department")).id();
    }

    @AfterAll
    void stop() {
        if (context != null) context.close();
        if (factory != null) factory.destroy();
    }

    private void requireDisposableDatabase() {
        assertTrue(jdbc.queryForObject("select current_database()", String.class).matches("catalog_test_[0-9a-f]{32}"),
                "Integration tests require an explicitly disposable catalog_test_<uuid> database");
    }

    private Variant variant(String sku, String size, String price, boolean active) {
        return new Variant(sku, "Size " + size, Map.of("size", size), new Money(new BigDecimal(price), "INR"), active);
    }

    private Product create(String name, Variant... variants) {
        return admin.createProduct(new ProductInput(name, "Description", category, List.of(variants), null));
    }

    private Product publish(Product product) { return admin.changeProductStatus(product.id(), product.version(), Status.PUBLISHED); }

    private ProductSearch search(String query, Sort sort, int page, int size) {
        return new ProductSearch(new PageRequest(page, size), query, null, sort);
    }

    @Test
    void roundTripsVariantsOptionsExactPricesImagesAndDisplayOrder() {
        Image image = new Image("https://example.test/product.jpg", "Product");
        Product product = admin.createProduct(new ProductInput("Shirt", "Cotton", category,
                List.of(variant("Z-SKU", "M", "1499.20", true), variant("A-SKU", "L", "1599", false)), image));
        assertEquals(List.of("Z-SKU", "A-SKU"), product.variants().stream().map(Variant::sku).toList());
        assertEquals(new BigDecimal("1499.20"), product.variants().getFirst().price().amount());
        assertEquals(image, product.image());
        assertEquals(product, admin.getProduct(product.id()));
    }

    @Test
    void shopperProjectionAndSearchHideDraftArchivedAndInactiveVariantData() {
        Product published = publish(create("Shirt", variant("VISIBLE", "M", "100", true), variant("PRIVATE", "Secret", "1", false)));
        create("Draft secret", variant("DRAFT", "M", "5", true));
        Product archived = publish(create("Archived", variant("ARCHIVED", "M", "10", true)));
        admin.changeProductStatus(archived.id(), archived.version(), Status.ARCHIVED);
        assertEquals(List.of(published.id()), browse.browseProducts(search("", Sort.PRICE_ASC, 0, 20)).items().stream().map(PublishedProduct::id).toList());
        PublishedProduct view = browse.getPublishedProduct(published.id());
        assertEquals(List.of("VISIBLE"), view.variants().stream().map(Variant::sku).toList());
        assertEquals(new BigDecimal("100.00"), view.priceFrom().amount());
        assertTrue(browse.browseProducts(search("private", null, 0, 20)).items().isEmpty());
        assertTrue(browse.browseProducts(search("secret", null, 0, 20)).items().isEmpty());
        assertEquals(1, admin.findProducts(new ProductCriteria(search("private", null, 0, 20), null, null)).totalElements());
        assertThrows(CatalogNotFoundException.class, () -> browse.getPublishedProduct(archived.id()));
    }

    @Test
    void literalSearchAndAllTermsAndCategoryFiltersAreBounded() {
        Product percent = publish(create("Cotton 100%_!", variant("LITERAL", "Blue", "10", true)));
        publish(create("Cotton plain", variant("PLAIN", "Red", "20", true)));
        assertEquals(List.of(percent.id()), browse.browseProducts(search("%_!", null, 0, 20)).items().stream().map(PublishedProduct::id).toList());
        assertEquals(1, browse.browseProducts(search("clothing blue", null, 0, 20)).totalElements());
        assertEquals(0, browse.browseProducts(search("blue red", null, 0, 20)).totalElements());
        assertEquals(0, browse.browseProducts(search("' or 1=1 --", null, 0, 20)).totalElements());
        ProductSearch noCategory = new ProductSearch(new PageRequest(0, 20), "", 999L, null);
        assertEquals(0, browse.browseProducts(noCategory).totalElements());
    }

    @Test
    void paginationAndPriceSortUseOnlyActivePricesWithDeterministicIdTies() {
        Product a = publish(create("Same", variant("A", "M", "30", true), variant("A-INACTIVE", "L", "1", false)));
        Product b = publish(create("Same", variant("B", "M", "20", true)));
        Product c = publish(create("Same", variant("C", "M", "20", true)));
        assertEquals(List.of(b.id(), c.id(), a.id()), browse.browseProducts(search("", Sort.PRICE_ASC, 0, 20)).items().stream().map(PublishedProduct::id).toList());
        Page<PublishedProduct> page = browse.browseProducts(search("", Sort.NAME_ASC, 1, 1));
        assertEquals(3, page.totalElements());
        assertEquals(b.id(), page.items().getFirst().id());
        assertTrue(browse.browseProducts(search("", Sort.NAME_ASC, 99, 1)).items().isEmpty());
    }

    @Test
    void exactStaffSkuFilterIncludesInactiveVariants() {
        Product product = create("Product", variant("ACTIVE", "M", "10", true), variant("OLD", "L", "9", false));
        assertEquals(product.id(), admin.findProducts(new ProductCriteria(search("", null, 0, 20), Status.DRAFT, "old")).items().getFirst().id());
    }

    @Test
    void globalSkuCollisionRollsBackNewProductAndEarlierChildInsert() {
        Product original = create("Owner", variant("Z-TAKEN", "M", "10", true));
        CatalogConflictException error = assertThrows(CatalogConflictException.class,
                () -> create("Conflict", variant("A-NEW", "M", "20", true), variant("Z-TAKEN", "L", "30", true)));
        assertEquals(CatalogConflictException.Kind.SKU, error.kind());
        assertNotNull(error.getCause());
        assertEquals(1, count("products"));
        assertEquals(1, count("variants"));
        assertEquals(original, admin.getProduct(original.id()));
    }

    @Test
    void failedVariantAdditionRollsBackParentVersionAndMetadata() {
        create("Other", variant("Z-TAKEN", "M", "1", true));
        Product original = create("Original", variant("OWN", "M", "10", true));
        assertThrows(CatalogConflictException.class, () -> admin.replaceProduct(original.id(), original.version(),
                new ProductInput("Must rollback", "", category,
                        List.of(variant("OWN", "M", "11", true), variant("A-NEW", "L", "12", true), variant("Z-TAKEN", "XL", "13", true)), null)));
        assertEquals(original, admin.getProduct(original.id()));
        assertEquals(2, count("variants"));
    }

    @Test
    void archivedAndInactiveSkusRemainReservedAndCannotBeReparented() {
        Product original = create("Original", variant("RESERVED", "M", "10", false));
        admin.changeProductStatus(original.id(), original.version(), Status.ARCHIVED);
        assertThrows(CatalogConflictException.class, () -> create("Another", variant("RESERVED", "M", "20", true)));
        assertEquals(original.id(), jdbc.queryForObject("select product_id from variants where sku='RESERVED'", Long.class));
    }

    @Test
    void categoryNameUniquenessIsNormalizedAndVersioned() {
        assertEquals(CatalogConflictException.Kind.CATEGORY_NAME, assertThrows(CatalogConflictException.class,
                () -> admin.createCategory(new CategoryInput(" clothing ", ""))).kind());
        Category updated = admin.replaceCategory(category, 0, new CategoryInput("Apparel", ""));
        assertEquals(1, updated.version());
        assertThrows(StaleVersionException.class, () -> admin.replaceCategory(category, 0, new CategoryInput("Wrong", "")));
    }

    @Test
    void callerTransactionRollbackIncludesProductsVariantsOptionsAndCategoryEdits() {
        TransactionTemplate outer = new TransactionTemplate(transactions);
        assertThrows(IllegalStateException.class, () -> outer.executeWithoutResult(status -> {
            create("Rollback", variant("ROLLBACK", "M", "10", true));
            admin.replaceCategory(category, 0, new CategoryInput("Rollback", ""));
            throw new IllegalStateException("Simulated caller failure");
        }));
        assertEquals(0, count("products"));
        assertEquals(0, count("variants"));
        assertEquals(0, count("variant_options"));
        assertEquals("Clothing", admin.getCategory(category).name());
    }

    @Test
    void simultaneousSkuReservationsHaveOneWinnerWithoutPartialRows() throws Exception {
        List<Object> results = race(
                () -> create("First", variant("Z", "M", "10", true), variant("A", "L", "20", true)),
                () -> create("Second", variant("A", "L", "30", true), variant("Z", "M", "40", true)));
        assertEquals(1, results.stream().filter(Product.class::isInstance).count());
        assertEquals(1, results.stream().filter(CatalogConflictException.class::isInstance).count());
        assertEquals(1, count("products"));
        assertEquals(2, count("variants"));
    }

    @Test
    void simultaneousCategoryCreationHasOneWinner() throws Exception {
        List<Object> results = race(() -> admin.createCategory(new CategoryInput("New", "")),
                () -> admin.createCategory(new CategoryInput(" new ", "")));
        assertEquals(1, results.stream().filter(Category.class::isInstance).count());
        assertEquals(1, results.stream().filter(CatalogConflictException.class::isInstance).count());
        assertEquals(2, count("categories"));
    }

    @Test
    void databaseCompareAndSetRejectsOneConcurrentWriterWithoutMixedVariantPrices() throws Exception {
        Product product = create("Original", variant("M", "M", "10", true), variant("L", "L", "20", true));
        gatedUpdate = "update ProductEntity";
        updateGate = new CyclicBarrier(2);
        List<Object> results = race(
                () -> admin.replaceProduct(product.id(), 0, new ProductInput("First", "", category,
                        List.of(variant("M", "M", "100", true), variant("L", "L", "200", true)), null)),
                () -> admin.replaceProduct(product.id(), 0, new ProductInput("Second", "", category,
                        List.of(variant("M", "M", "300", true), variant("L", "L", "400", true)), null)));
        assertEquals(1, results.stream().filter(Product.class::isInstance).count());
        assertEquals(1, results.stream().filter(StaleVersionException.class::isInstance).count());
        Product winner = (Product) results.stream().filter(Product.class::isInstance).findFirst().orElseThrow();
        assertEquals(winner, admin.getProduct(product.id()));
        assertEquals(1, winner.version());
    }

    @Test
    void databaseCompareAndSetAlsoProtectsConcurrentCategoryWrites() throws Exception {
        gatedUpdate = "update CategoryEntity";
        updateGate = new CyclicBarrier(2);
        List<Object> results = race(() -> admin.replaceCategory(category, 0, new CategoryInput("First", "")),
                () -> admin.replaceCategory(category, 0, new CategoryInput("Second", "")));
        assertEquals(1, results.stream().filter(Category.class::isInstance).count());
        assertEquals(1, results.stream().filter(StaleVersionException.class::isInstance).count());
        assertEquals(1, admin.getCategory(category).version());
    }

    @Test
    void shopperPageKeepsItsSnapshotIfPublishingChangesBetweenIdAndAggregateQueries() throws Exception {
        Product product = publish(create("Snapshot", variant("SNAPSHOT", "M", "100", true)));
        readPaused = new CountDownLatch(1);
        releaseRead = new CountDownLatch(1);
        var worker = Executors.newSingleThreadExecutor();
        try {
            var reading = worker.submit(() -> browse.browseProducts(search("", null, 0, 20)));
            assertTrue(readPaused.await(5, TimeUnit.SECONDS));
            Product draft = admin.changeProductStatus(product.id(), product.version(), Status.DRAFT);
            admin.replaceProduct(draft.id(), draft.version(), new ProductInput("Snapshot", "", category,
                    List.of(variant("SNAPSHOT", "M", "1", false)), null));
            releaseRead.countDown();
            Page<PublishedProduct> original = reading.get(10, TimeUnit.SECONDS);
            assertEquals(1, original.totalElements());
            assertEquals(new BigDecimal("100.00"), original.items().getFirst().priceFrom().amount());
            assertThrows(CatalogNotFoundException.class, () -> browse.getPublishedProduct(product.id()));
        } finally {
            releaseRead.countDown();
            readPaused = null;
            worker.shutdownNow();
            assertTrue(worker.awaitTermination(10, TimeUnit.SECONDS));
        }
    }

    @Test
    void blockedWriterFailsWithinDatabaseLockBudgetAndDoesNotPartiallyCommit() throws Exception {
        Product original = create("Original", variant("LOCKED", "M", "10", true));
        var worker = Executors.newSingleThreadExecutor();
        try (var connection = dataSource.getConnection()) {
            connection.setAutoCommit(false);
            try (var statement = connection.prepareStatement("select id from products where id=? for update")) {
                statement.setLong(1, original.id());
                statement.executeQuery().close();
            }
            var waiting = worker.submit(() -> admin.replaceProduct(original.id(), original.version(),
                    new ProductInput("Must not commit", "", category, original.variants(), null)));
            ExecutionException failure = assertThrows(ExecutionException.class, () -> waiting.get(6, TimeUnit.SECONDS));
            assertInstanceOf(RuntimeException.class, failure.getCause());
            connection.rollback();
        } finally {
            worker.shutdownNow();
            assertTrue(worker.awaitTermination(10, TimeUnit.SECONDS));
        }
        assertEquals(original, admin.getProduct(original.id()));
    }

    private long count(String table) { return jdbc.queryForObject("select count(*) from " + table, Long.class); }

    private List<Object> race(Callable<?> first, Callable<?> second) throws Exception {
        CyclicBarrier start = new CyclicBarrier(2);
        var workers = Executors.newFixedThreadPool(2);
        try {
            var one = workers.submit(() -> { start.await(5, TimeUnit.SECONDS); return outcome(first); });
            var two = workers.submit(() -> { start.await(5, TimeUnit.SECONDS); return outcome(second); });
            return List.of(one.get(15, TimeUnit.SECONDS), two.get(15, TimeUnit.SECONDS));
        } finally {
            updateGate = null;
            workers.shutdownNow();
            assertTrue(workers.awaitTermination(10, TimeUnit.SECONDS));
        }
    }

    private Object outcome(Callable<?> operation) throws Exception {
        try { return operation.call(); }
        catch (CatalogConflictException | StaleVersionException expected) { return expected; }
    }
}
