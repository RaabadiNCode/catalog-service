# Catalog v1 design

Status: variant/public/INR model confirmed by the user. The domain/application foundation is in catalog-service; persistence/HTTP/security/runtime and live routes are still pending. The accompanying catalog.openapi.json defines the revised contract, not active endpoints.

## Confirmed decisions

The user chose product variants, public published browsing and initial INR, with location-based currency later if needed. Existing frontend products remain fictional and are not seeded as real inventory/catalog data. No product category is hard-coded from the demo UI.

| Decision | Current contract |
|---|---|
| Product shape | Product aggregate owns 1–100 variants; each has immutable SKU/options identity, name, positive price and active flag. Up to five option axes; identical axes and unique combinations within a product. A simple product can have one base variant with no axes. |
| Shopper visibility | Public reads expose published products and active variants only; drafts/archived products look absent. Inactive SKUs/prices never appear in the shopper projection. |
| Initial currency | INR with two fractional digits, explicit in every price. Application enforces the configured store currency; no amount is relabeled or automatically converted. |
| Service/data boundary | catalog-service owns categories, products, variant/SKU identity, pricing and image metadata; catalog_db/persistence comes next. Inventory owns stock/reservations; catalog returns no invented availability. |
| Profile/security | Preserve verified profile behavior and both JWT validation layers. No Keycloak settings changed or catalog permissions activated. |

Location-based display/pricing is feasible later, but needs an explicit market selection and either maintained market price lists or versioned FX quotes with rounding/freshness/checkout-currency rules. Locale or geolocation alone must not change the currency label on an unchanged numeric amount. The first slice stores/sells INR only; no FX/provider/location lookup is added. The Money value type represents explicit currencies without performing conversion, allowing a later policy without silently migrating old prices.


## Model

| Type | Fields and rules |
|---|---|
| Category | Generated ID; name 1–100 characters; description up to 1,000; optimistic version and timestamps. Flat categories initially. Case-normalized name uniqueness prevents accidental duplicates. No category delete/tree feature in this slice. |
| Product | Generated ID; immutable canonical SKU; name 1–160; plain-text description up to 5,000; one category; price; optional presentation color 1–100; optional image metadata; draft/published/archived status; optimistic version and timestamps. |
| SKU | Strip surrounding whitespace, uppercase with Locale.ROOT; 1–64 ASCII letters/digits/dot/underscore/hyphen, starting with a letter/digit. Identifies a variant, not a product-level price. Globally unique within this catalog, never reassigned to another variant/product, including after deactivation/archive. It is not a stock count. |
| Price | Positive BigDecimal amount and explicit currency. No float/double arithmetic, exchange conversion, discounts, tax calculation or checkout total in catalog v1. Enforce initial INR at the application boundary; all variants within a product use one currency. |
| Image | Optional externally supplied HTTPS URL up to 2,048 and required plain alt text 1–160 when present. Treat it as metadata: do not fetch URLs or add an upload/storage provider. Storage workflow is S-01. Reject URL userinfo, query and fragment to keep metadata stable and avoid persisting provider-secret/signed URLs. No HTTP server fetch is performed. |

Use framework-free domain/application types and validate outside HTTP. HTTP DTOs, JPA entities and domain objects stay separate. Generated database IDs may be BIGINT internally; serialize API IDs as opaque decimal strings to fit the existing frontend's string identifiers. Clients must not infer SKU, sequence or ownership from an ID.

Store money as an exact decimal. Initial API amounts are positive INR decimal strings with at most two fractional digits, for example {"amount":"1499.00","currency":"INR"}. Internal NUMERIC(19,4) compatibility allows up to 15 integral digits; domain values may normalize trailing zeros without changing value, but cannot round a nonrepresentable amount. No zero-price/free-item policy, FX conversion or automatic location-based relabeling is enabled. Shopper priceFrom is computed from active variants only, never from a product-level price or inactive variant.


Strip human text, reject blank required values/control characters, and reject oversized values before persistence. Category IDs must identify a catalog-owned category. Do not create foreign keys to user-service or future inventory/order databases. No customer/profile record is required to browse or manage product metadata beyond the authorization policy.

## Lifecycle and concurrency

- Creation produces a draft. Only published products appear in shopper results; draft/archived IDs return 404 on shopper reads, including for staff.
- Draft → published requires a valid category, mandatory text, valid variant identities/prices and at least one active variant. Published → draft unpublishes. Draft/published → archived hides the product without reusing its ID/SKU. Archived → draft is an explicit restore; publishing must pass validation again.
- Staff editing published metadata makes the replacement visible only after its local database transaction commits. This slice does not implement separate pending edits or scheduled publishing. Existing variant SKUs/options identities must remain in replacements; deactivate obsolete variants. Add new combinations with new SKUs. Axes cannot change while retained SKUs depend on them. Public reads project active variants into a separate read type, preventing accidental use of a filtered shopper aggregate as a full staff write.
- Require the exact strong ETag from the admin GET in `If-Match` for product/category replacement and status changes. Missing precondition returns 428; a stale version returns 412. Check the version in the database write as well as at HTTP mapping. Never overwrite a winning concurrent update.
- Treat ETags as opaque. Example: `"product-42-v3"`. Return the new ETag after the committed write. Two writes using the same ETag must yield one success and one stale-write failure. Repeating a status change to its current status may return the unchanged snapshot when the precondition still matches.
- POST does not promise exactly-once creation: duplicate SKU/category-name races return 409. After a lost create response, staff can query by SKU to resolve the result. Do not blindly retry an ambiguous POST, add generic retry layers or fabricate success.

## API contract (not yet active)

Routes are proposed only. Do not alter the existing gateway allowlist until corresponding handlers/security checks are implemented and verified.

| Method/path | Purpose | Candidate access |
|---|---|---|
| GET `/api/catalog/products` | Page published products; optional category ID and text search | Public published browsing |
| GET `/api/catalog/products/{id}` | Published product detail; unpublished looks absent | Public published browsing |
| GET `/api/catalog/categories` | Page categories; no product drafts included | Public published browsing |
| GET `/api/admin/catalog/products` | Staff search including drafts/archived; status/SKU filters | Catalog audience + `catalog-write` |
| GET `/api/admin/catalog/products/{id}` | Staff detail with ETag | Catalog audience + `catalog-write` |
| POST `/api/admin/catalog/products` | Create draft; return 201, Location and ETag | Catalog audience + `catalog-write` |
| PUT `/api/admin/catalog/products/{id}` | Replace metadata/variants; If-Match required; retain old SKU/options identities and status | Catalog audience + `catalog-write` |
| PUT `/api/admin/catalog/products/{id}/status` | Change status with If-Match | Catalog audience + `catalog-write` |
| GET `/api/admin/catalog/categories` | Staff category page | Catalog audience + `catalog-write` |
| GET `/api/admin/catalog/categories/{id}` | Staff category detail with ETag | Catalog audience + `catalog-write` |
| POST `/api/admin/catalog/categories` | Create category; return 201, Location and ETag | Catalog audience + `catalog-write` |
| PUT `/api/admin/catalog/categories/{id}` | Replace category fields with If-Match | Catalog audience + `catalog-write` |

Lists use zero-based page, size 1–100 (default 20), items and totalElements. Product sorts are whitelisted (`name-asc`, `name-desc`, `price-asc`, `price-desc`); append ID ascending as a deterministic tie-breaker. Categories sort by normalized name then ID. Offset pages are live views, not a stable multi-page snapshot during concurrent edits.

Search is bounded to 100 characters/10 whitespace-separated terms, case-insensitive, with all terms required across product name, category name, and the appropriate variant SKU/name/options. Public search/sort must consider active variants only; staff filters may find inactive SKUs. Price sorting uses the lowest active variant price (no active price sorts last for staff). Escape SQL LIKE metacharacters and bind values; accept no SQL/order fragments. Shopper queries always enforce published status server-side; a status query cannot reveal drafts. A public detail request for an unpublished ID returns the same 404 as an unknown ID. No stock/availability field is returned.

Use the existing core success envelope for business responses and core error envelope for business failures. Planned business error codes: VALIDATION_ERROR (400), PRODUCT_NOT_FOUND/CATEGORY_NOT_FOUND (404), SKU_IN_USE/CATEGORY_NAME_IN_USE/INVALID_STATUS_CHANGE (409), STALE_VERSION (412) and PRECONDITION_REQUIRED (428). No rejected values or SQL/provider details in errors. Authentication/authorization failures retain 401 with bearer challenge / 403 semantics; a uniform security error body is not promised by this design because existing gateway/security errors are not all core envelopes (R-03).

## Authorization proposal and protected changes

Follow `AUTHORIZATION.md`. Proposed staff access requires a valid `commerce` caller token, the `catalog-service` audience and only `resource_access["catalog-service"].roles` containing `catalog-write`. Both gateway and catalog-service enforce it. Realm-wide admin strings, roles from another resource, identity headers and a service-account subject grant no bypass. Staff read access to drafts uses this same initial permission; no profile-admin access is introduced.

Clients should omit Authorization on anonymous catalog GETs. A provided bearer token is still validated; do not silently accept an invalid token. The current profile token has no promised catalog audience. Any new catalog client/role/audience mapper or staff assignment needs a separate exact Keycloak change proposal and approval; nothing is applied here. Machine calls remain deferred until there is a concrete caller/operation. Existing `commerce` and profile validation must remain intact.

## Delivery slices and gates

1. Confirmed: variants, public published browsing, INR. Revised this contract before implementing the foundation.
2. Create the authorized `catalog-service` repository with AGENTS/README/local plan, a plain tested model and use cases, and local Maven verification. Follow the standing public RaabadiNCode source-repository instruction; record access/push blockers. No CI/CD, registry helpers or publication workflows.
3. Add PostgreSQL persistence with its own `catalog_db` and service credentials, actual adapter/race/rollback tests and controlled local setup. Existing PostgreSQL volumes/init scripts must not be reset or assumed to rerun. Do not change user_db or Keycloak data.
4. Add REST DTO mapping, paginated published reads, staff APIs, signed-token tests and gateway routing. Keep staff paths fail-closed until the exact Keycloak configuration has approval and real authorized/unauthorized tokens can verify it. Implement the resource audience/permission checks in code first with isolated test fixtures.
5. Add repository-local Docker/runtime/development source reload and platform integration; verify direct/gateway requests, draft visibility, optimistic updates, duplicates and restart persistence. Then connect the frontend in a separate reviewed change, replacing fictional in-memory data rather than mixing mock and live catalog records silently.

Do not build inventory, cart, checkout, notifications, storage providers, Redis, Kafka or Elasticsearch as part of this catalog slice. No cache/read-replica/HA claim is made; browsing correctness is based on committed catalog data. Backup/migration/availability objectives remain release-readiness work.

## Acceptance evidence for implementation

Require framework-free domain/application compilation; money/validation/status tests; real database uniqueness, simultaneous SKU creation and stale-write tests; rollback and public draft-hiding checks; pagination/search/sort boundaries; authentication/client/audience/resource-role tests at both layers; direct/gateway staff and shopper flows; preserved profile regression; isolated source build plus local Docker/reload verification. A draft document or schema check does not establish any of these runtime outcomes.
