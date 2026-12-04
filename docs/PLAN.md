# Catalog plan

Last updated: 2026-12-04 (Asia/Kolkata)

| Work | Status | Evidence / next action |
|---|---|---|
| Variants/public browsing/INR decision | Confirmed by user | Each variant has its own SKU/options/price. Future location-based currency needs an explicit market/pricing policy. |
| Domain/application foundation | Implemented and locally verified | Final isolated Maven verify passed 40 tests with zero skips: 26 domain, 13 use-case, 1 JDK-only architecture compile. No database/HTTP/runtime claims. |
| PostgreSQL adapter and catalog_db | Planned | Next slice: service-owned data, global SKU/category uniqueness, optimistic version checks and real database race/rollback tests. |
| REST/security/gateway | Planned | Public published/active-variant projection; admin permission/audience at both layers. Keycloak changes require approval; no current routes. |
| Docker/source reload | Planned | Add with runnable application; preserve backend Compose/data identity. |
| Public source repository | Published and verified | Public RaabadiNCode/catalog-service main matched local source HEAD after the initial push; origin/main tracking configured. No packages/images or CI/CD published. |

C-01 is not complete from foundation tests alone. Actual database, HTTP/security, gateway and local runtime evidence remain required. Existing user-service scope stays unchanged.

2026-12-04 C-01 foundation: Implemented immutable variant/product/category/money/image/lifecycle models, distinct shopper/staff ports, repository contracts and plain use-case service. Shopper projection hides inactive variants and calculates priceFrom from active INR variants. Replacements retain SKU/options identities; stale reads and adapter stale-write failures do not produce success or retries. Initial isolated verify passed 39 tests; final ASCII-SKU/immutable-search refinement is awaiting rerun. These are domain/application tests using a test-only port stub, not database or HTTP evidence. No runtime/database/gateway/Keycloak changes.

2026-12-04 final foundation checks: sibling-free container copy passed offline Maven verify with all 40 tests, zero failures/errors/skips. Domain/app compile against only the JDK. Contract checks passed with 103 local references, explicit INR, variant prices/options, active-only shopper schemas and public-read declarations; no external full OpenAPI validator is installed. Source exclusions/token/private-key marker scan passed. Public GitHub repo lookup returned 404; noninteractive GitHub credential exists without printing it. Standing source-publication step is next.

2026-12-04 source publication: Public RaabadiNCode/catalog-service was created/verified through GitHub API using an existing noninteractive credential without printing it. Source commit/push verification is pending. Optional host reactor validate initially failed because the com.rnc:parent cache artifact was missing; installing the local parent POM is the documented prerequisite, not a source fallback or remote artifact publication. Isolated container verify still passed all 40 tests.

2026-12-04 publication verified: Public GitHub metadata confirmed RaabadiNCode/catalog-service with default main; git ls-remote main matched initial foundation commit 207dd695a69a and the working tree was clean. Used the authenticated account's GitHub noreply metadata, without printing credentials. Host parent POM install passed, followed by offline optional seven-project reactor validate. No full reactor tests claimed; standalone foundation verify passed 40 tests. The next implementation is PostgreSQL persistence/catalog_db setup with real uniqueness/stale-write/rollback tests, then REST/security/gateway and Docker/source reload. Keycloak changes remain approval-gated.
