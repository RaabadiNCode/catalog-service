package com.rnc.catalogservice.adapter.persistence;

import com.rnc.catalogservice.domain.Category;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import jakarta.persistence.Version;
import java.time.Instant;

@Entity
@Table(name = "categories", uniqueConstraints = @UniqueConstraint(name = "uk_catalog_category_name", columnNames = "name_key"))
public class CategoryEntity {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(nullable = false, length = 100)
    private String name;
    @Column(name = "name_key", nullable = false, length = 300)
    private String nameKey;
    @Column(nullable = false, length = 1000)
    private String description;
    @Version
    private long version;
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected CategoryEntity() { }

    CategoryEntity(Category category) {
        name = category.name();
        nameKey = category.nameKey();
        description = category.description();
        createdAt = category.createdAt();
        updatedAt = category.updatedAt();
    }

    Long id() { return id; }
    Category toDomain() { return new Category(id, name, description, version, createdAt, updatedAt); }
}
