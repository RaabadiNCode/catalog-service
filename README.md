# catalog-service

Source: [RaabadiNCode/catalog-service](https://github.com/RaabadiNCode/catalog-service)

Variant-based catalog foundation: products own separately priced/SKU-identified variants, categories and publication state. Shoppers will browse published products publicly. Initial selling currency is INR; locale-based display/pricing/conversion is deferred.

This first slice is plain domain/application code. It is not yet a running HTTP service. PostgreSQL persistence, REST/security adapters, gateway routes, database setup and Docker/source reload come in subsequent slices; no in-memory production adapter substitutes for persistence.

Require Java 21. Run `.\mvnw.cmd verify`. Maven resolves `com.rnc:parent:1.0-SNAPSHOT` from the local cache or a future configured artifact repository; no sibling POM/source is read by this build. In the local workspace, install parent first if needed. Source publication does not publish a Maven artifact.

Business schema and public API live in docs/CATALOG.md and docs/catalog.openapi.json. Local progress is docs/PLAN.md. There is no CI/CD, deployment or artifact/image publication configured.

Verified foundation: isolated offline Maven verify passed 40 tests with no skips, including JDK-only domain/application compilation. This is not database, HTTP, JWT or Docker runtime verification. The planned access contract is docs/AUTHORIZATION.md.
