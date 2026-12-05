# Catalog persistence

The adapter stores service-owned categories, products, variants and variant options in PostgreSQL. Inner layers remain JDK-only; `CatalogConfiguration` composes `JpaCatalogRepository`, the plain use-case service and outer transaction templates. HTTP/security, gateway routes and application/Docker startup are not implemented yet.

## Integrity and transactions

Categories have a unique normalized name key. Variant SKUs have one global unique constraint; archived/inactive variants stay reserved. The adapter inserts new variants rather than merging another product's SKU entity, and validates retained SKU/options identities before replacement. New SKU inserts use a consistent SKU order while a separate position preserves presentation order.

Writes compare the expected version in the database update and increment it atomically. A losing update raises `StaleVersionException` before child writes. Any later child uniqueness failure rolls back the parent version/metadata as well. Known named uniqueness constraints map to typed catalog conflicts with their causes retained; unrelated database errors are not turned into success. No transaction retries are added.

Standalone reads use read-only repeatable-read transactions, keeping page IDs, aggregates and totals in one snapshot. Product metadata, variants and options are hydrated in one scalar query without a paged collection fetch or first-level entity-cache ambiguity. Writes use read-committed. Calls join an existing caller transaction, preserving its isolation and rollback semantics; a caller supplies its own wider unit-of-work policy.

Default transaction budgets are five seconds for reads and ten for writes, configurable with `catalog.transaction.read-timeout-seconds` and `catalog.transaction.write-timeout-seconds`. These are configured limits, not measured service-level guarantees. The blocked-writer test uses an explicit one-second PostgreSQL lock budget and verifies failure without partial commit.

Public queries force published status and match only active variant names/SKUs/options. Price ordering uses the lowest active price; staff products with no active price sort last. Search terms are bound parameters with literal LIKE escaping, all terms must match, and sort columns are an enum whitelist with ID tie-breakers. Results hydrate only the bounded selected page. A page beyond the JDBC integer offset range is empty only when beyond the actual total; otherwise it is rejected rather than returning false data.

## Local database

In the integrated workspace, run from `platform`:

```powershell
python scripts/catalog-db.py
python scripts/catalog-db.py --check
```

The helper uses the existing Compose PostgreSQL server and project identity. It initializes only missing catalog login values in ignored `.env`, creates `catalog_db` with a restricted owner, and verifies TCP login through Docker DNS. It preserves existing passwords, ownership, other environment values and data volumes. An existing conflicting owner/privileged role or missing existing password fails without resetting it. Generated passwords are not printed or placed in command arguments. `--check` makes no database/environment writes.

The helper provisions the database/role, not application tables or seed products. Hibernate `update` remains the local development schema choice when the application is bootstrapped in the next runtime slice. The existing user database/schema and Keycloak are unchanged. Standalone users may provision an equivalent owned PostgreSQL database through their normal tools; the Maven build does not read platform files.

## Database tests

Normal `verify` runs the 40 domain/application/architecture tests; database tests are skipped unless explicitly configured. Create a disposable database named `catalog_test_` plus 32 lowercase hexadecimal characters, then supply:

- `CATALOG_TEST_DB_URL`: JDBC PostgreSQL URL for that disposable database.
- `CATALOG_TEST_DB_USER` and `CATALOG_TEST_DB_PASSWORD`: its owner credentials.

Run `mvnw verify`. The 16 real JPA/PostgreSQL tests assert the database name before schema creation/truncation, create/drop their schema, and exercise round trips, price/option projection, literal search/paging, SKU/category races, forced concurrent version updates, parent/child/caller rollback, snapshot consistency and bounded lock failure. Remove the disposable database afterward. No configured development database is accepted as the test target.

The integration harness used during this change created and removed random disposable databases and passed all 56 tests with zero skips. This is persistence evidence, not HTTP/JWT/gateway/runtime verification. Controlled schema migrations, production privileges/objectives and recovery evidence remain future work.
