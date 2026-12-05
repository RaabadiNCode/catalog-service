# catalog-service

Source: [RaabadiNCode/catalog-service](https://github.com/RaabadiNCode/catalog-service)

Variant-based catalog foundation: products own separately priced/SKU-identified variants, categories and publication state. Shoppers will browse published products publicly. Initial selling currency is INR; locale-based display/pricing/conversion is deferred.

Domain/application code remains framework-free. PostgreSQL/JPA persistence and outer transaction wiring are implemented and tested. This is not yet a running HTTP service: REST/security adapters, gateway routes and application/Docker startup remain pending. The local catalog database/role is provisioned; application tables initialize with the later runtime bootstrap. No in-memory production adapter substitutes for persistence.

Require Java 21. Run `.\mvnw.cmd verify`. Maven resolves `com.rnc:parent:1.0-SNAPSHOT` from the local cache or a future configured artifact repository; no sibling POM/source is read by this build. In the local workspace, install parent first if needed. Source publication does not publish a Maven artifact.

Business schema and public API live in docs/CATALOG.md and docs/catalog.openapi.json. Local progress is docs/PLAN.md. There is no CI/CD, deployment or artifact/image publication configured.

Latest isolated Maven verify passed 56 tests with no skips, including 16 real PostgreSQL/JPA tests and JDK-only inner-layer compilation. Database tests are opt-in; ordinary verify runs 40 tests and skips the 16 database cases. HTTP, JWT and Docker runtime verification remain pending. The planned access contract is docs/AUTHORIZATION.md.

Persistence setup, transaction behavior and integration-test variables are documented in [PERSISTENCE.md](docs/PERSISTENCE.md). Local schema evolution remains Hibernate update when runtime startup is added; no Flyway or delivery automation was introduced.
