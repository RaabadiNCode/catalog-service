package com.rnc.catalogservice.adapter.persistence;

import com.rnc.catalogservice.application.CatalogNotFoundException;
import com.rnc.catalogservice.application.StaleVersionException;
import com.rnc.catalogservice.application.model.Page;
import com.rnc.catalogservice.application.model.PageRequest;
import com.rnc.catalogservice.application.model.ProductCriteria;
import com.rnc.catalogservice.application.model.ProductSearch;
import com.rnc.catalogservice.application.port.out.CatalogRepository;
import com.rnc.catalogservice.domain.Category;
import com.rnc.catalogservice.domain.InvalidCatalogException;
import com.rnc.catalogservice.domain.Product;
import com.rnc.catalogservice.domain.Status;
import com.rnc.catalogservice.domain.Variant;
import jakarta.persistence.EntityManager;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Supplier;
import java.util.stream.Collectors;

public final class JpaCatalogRepository implements CatalogRepository {
    private static final String PRODUCT_ROWS = """
            select new com.rnc.catalogservice.adapter.persistence.ProductRow(
                p.id, p.name, p.description, p.category.id, p.imageUrl, p.imageAlt,
                p.status, p.version, p.createdAt, p.updatedAt,
                v.id, v.sku, v.name, v.amount, v.currency, v.active, key(o), value(o))
            from ProductEntity p left join VariantEntity v on v.product = p left join v.options o
            """;
    private final EntityManager entities;

    public JpaCatalogRepository(EntityManager entities) { this.entities = Objects.requireNonNull(entities); }

    @Override
    public Product createProduct(Product product) {
        if (product.id() != null) throw new InvalidCatalogException("id", "New products must not have an ID");
        return write(() -> {
            CategoryEntity category = categoryEntity(product.categoryId());
            ProductEntity entity = new ProductEntity(product, category);
            entities.persist(entity);
            writeVariants(entity, product.variants(), Map.of());
            entities.flush();
            return findProduct(entity.id()).orElseThrow();
        });
    }

    @Override
    public Product updateProduct(Product product, long expectedVersion) {
        return write(() -> {
            Product current = findProduct(product.id()).orElseThrow(() -> missing(CatalogNotFoundException.Kind.PRODUCT));
            if (current.version() != expectedVersion) throw new StaleVersionException();
            product.requireRetainedVariants(current);
            CategoryEntity category = categoryEntity(product.categoryId());
            int changed = entities.createQuery("""
                    update ProductEntity p set p.name=:name, p.description=:description, p.category=:category,
                        p.imageUrl=:imageUrl, p.imageAlt=:imageAlt, p.status=:status, p.updatedAt=:updatedAt,
                        p.version=p.version+1 where p.id=:id and p.version=:version
                    """)
                    .setParameter("name", product.name()).setParameter("description", product.description())
                    .setParameter("category", category).setParameter("imageUrl", product.image() == null ? null : product.image().url())
                    .setParameter("imageAlt", product.image() == null ? null : product.image().alt())
                    .setParameter("status", product.status()).setParameter("updatedAt", product.updatedAt())
                    .setParameter("id", product.id()).setParameter("version", expectedVersion).executeUpdate();
            if (changed != 1) throw new StaleVersionException();
            ProductEntity entity = entities.find(ProductEntity.class, product.id());
            entities.refresh(entity);
            Map<String, VariantEntity> owned = entities.createQuery(
                    "select v from VariantEntity v where v.product.id=:id", VariantEntity.class)
                    .setParameter("id", product.id()).getResultList().stream()
                    .collect(Collectors.toMap(VariantEntity::sku, variant -> variant));
            writeVariants(entity, product.variants(), owned);
            entities.flush();
            return findProduct(product.id()).orElseThrow();
        });
    }

    private void writeVariants(ProductEntity product, List<Variant> variants, Map<String, VariantEntity> owned) {
        Map<String, Integer> positions = new HashMap<>();
        for (int index = 0; index < variants.size(); index++) positions.put(variants.get(index).sku(), index);
        // A consistent insertion order avoids opposing multi-SKU reservations; display order is stored separately.
        for (Variant variant : variants.stream().sorted(Comparator.comparing(Variant::sku)).toList()) {
            VariantEntity existing = owned.get(variant.sku());
            if (existing == null) entities.persist(new VariantEntity(variant, product, positions.get(variant.sku())));
            else existing.update(variant, positions.get(variant.sku()));
        }
    }

    @Override
    public Optional<Product> findProduct(long id) {
        return loadProducts(List.of(id), null).stream().findFirst();
    }

    private List<Product> loadProducts(List<Long> ids, Status requiredStatus) {
        if (ids.isEmpty()) return List.of();
        String filter = " where p.id in :ids" + (requiredStatus == null ? "" : " and p.status=:requiredStatus");
        var query = entities.createQuery(PRODUCT_ROWS + filter + " order by p.id, v.position, v.id, key(o)", ProductRow.class)
                .setParameter("ids", ids);
        if (requiredStatus != null) query.setParameter("requiredStatus", requiredStatus);
        Map<Long, List<ProductRow>> grouped = new LinkedHashMap<>();
        for (ProductRow row : query.getResultList()) {
            grouped.computeIfAbsent(row.productId(), ignored -> new ArrayList<>()).add(row);
        }
        return ids.stream().filter(grouped::containsKey).map(id -> ProductRow.assemble(grouped.get(id))).toList();
    }

    @Override
    public Page<Product> findPublishedProducts(ProductSearch search) { return search(search, Status.PUBLISHED, null, true); }

    @Override
    public Page<Product> findProducts(ProductCriteria criteria) { return search(criteria.search(), criteria.status(), criteria.sku(), false); }

    private Page<Product> search(ProductSearch search, Status status, String sku, boolean publishedOnly) {
        StringBuilder filter = new StringBuilder(" where 1=1");
        Map<String, Object> parameters = new LinkedHashMap<>();
        if (status != null) { filter.append(" and p.status=:status"); parameters.put("status", status); }
        if (search.categoryId() != null) { filter.append(" and p.category.id=:category"); parameters.put("category", search.categoryId()); }
        if (sku != null) {
            filter.append(" and exists (select v.id from VariantEntity v where v.product=p and v.sku=:sku)");
            parameters.put("sku", sku);
        }
        String active = publishedOnly ? " and v.active=true" : "";
        for (int index = 0; index < search.terms().size(); index++) {
            String parameter = "term" + index;
            String like = " like :" + parameter + " escape '!'";
            filter.append(" and (lower(p.name)").append(like).append(" or lower(p.category.name)").append(like)
                    .append(" or exists (select v.id from VariantEntity v where v.product=p").append(active)
                    .append(" and (lower(v.sku)").append(like).append(" or lower(v.name)").append(like).append("))")
                    .append(" or exists (select v.id from VariantEntity v join v.options o where v.product=p").append(active)
                    .append(" and (lower(key(o))").append(like).append(" or lower(value(o))").append(like).append(")))");
            parameters.put(parameter, "%" + escapeLike(search.terms().get(index)) + "%");
        }
        String price = "(select min(v.amount) from VariantEntity v where v.product=p and v.active=true)";
        String order = switch (search.sort()) {
            case NAME_ASC -> "lower(p.name) asc";
            case NAME_DESC -> "lower(p.name) desc";
            case PRICE_ASC -> price + " asc nulls last";
            case PRICE_DESC -> price + " desc nulls last";
        };
        var count = entities.createQuery("select count(p.id) from ProductEntity p" + filter, Long.class);
        var ids = entities.createQuery("select p.id from ProductEntity p" + filter + " order by " + order + ", p.id asc", Long.class);
        parameters.forEach((key, value) -> { count.setParameter(key, value); ids.setParameter(key, value); });
        if (search.page().offset() > Integer.MAX_VALUE) {
            long total = count.getSingleResult();
            if (search.page().offset() < total) throw new InvalidCatalogException("page", "Offset exceeds this adapter's range");
            return new Page<>(List.of(), search.page(), total);
        }
        List<Long> selected = ids.setFirstResult((int) search.page().offset()).setMaxResults(search.page().size()).getResultList();
        return new Page<>(loadProducts(selected, publishedOnly ? Status.PUBLISHED : null), search.page(), count.getSingleResult());
    }

    private static String escapeLike(String term) { return term.replace("!", "!!").replace("%", "!%").replace("_", "!_"); }

    @Override
    public Category createCategory(Category category) {
        if (category.id() != null) throw new InvalidCatalogException("id", "New categories must not have an ID");
        return write(() -> {
            CategoryEntity entity = new CategoryEntity(category);
            entities.persist(entity);
            entities.flush();
            entities.refresh(entity);
            return entity.toDomain();
        });
    }

    @Override
    public Category updateCategory(Category category, long expectedVersion) {
        return write(() -> {
            CategoryEntity entity = categoryEntity(category.id());
            int changed = entities.createQuery("""
                    update CategoryEntity c set c.name=:name, c.nameKey=:nameKey, c.description=:description,
                        c.updatedAt=:updatedAt, c.version=c.version+1 where c.id=:id and c.version=:version
                    """).setParameter("name", category.name()).setParameter("nameKey", category.nameKey())
                    .setParameter("description", category.description()).setParameter("updatedAt", category.updatedAt())
                    .setParameter("id", category.id()).setParameter("version", expectedVersion).executeUpdate();
            if (changed != 1) throw new StaleVersionException();
            entities.refresh(entity);
            return entity.toDomain();
        });
    }

    @Override
    public Optional<Category> findCategory(long id) {
        return Optional.ofNullable(entities.find(CategoryEntity.class, id)).map(CategoryEntity::toDomain);
    }

    @Override
    public Page<Category> findCategories(PageRequest page) {
        long count = entities.createQuery("select count(c.id) from CategoryEntity c", Long.class).getSingleResult();
        if (page.offset() > Integer.MAX_VALUE) {
            if (page.offset() < count) throw new InvalidCatalogException("page", "Offset exceeds this adapter's range");
            return new Page<>(List.of(), page, count);
        }
        List<Category> items = entities.createQuery("select c from CategoryEntity c order by c.nameKey, c.id", CategoryEntity.class)
                .setFirstResult((int) page.offset()).setMaxResults(page.size()).getResultList().stream().map(CategoryEntity::toDomain).toList();
        return new Page<>(items, page, count);
    }

    private CategoryEntity categoryEntity(Long id) {
        CategoryEntity category = id == null ? null : entities.find(CategoryEntity.class, id);
        if (category == null) throw missing(CatalogNotFoundException.Kind.CATEGORY);
        return category;
    }

    private static CatalogNotFoundException missing(CatalogNotFoundException.Kind kind) { return new CatalogNotFoundException(kind); }

    private static <T> T write(Supplier<T> operation) {
        try { return operation.get(); }
        catch (RuntimeException failure) { throw DatabaseErrors.translate(failure); }
    }
}
