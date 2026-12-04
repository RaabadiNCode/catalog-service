# Catalog authorization contract

This foundation has no HTTP/security adapter or active routes. These are implementation requirements, not deployed permissions.

- Public GETs will expose only published products and their active variants. Draft/archived IDs look absent. Requests supplying a bearer token must still validate it; clients can omit Authorization for public browsing.
- Staff routes under `/api/admin/catalog/**` will require the approved issuer, signature, token times, `azp=commerce`, the `catalog-service` audience and `catalog-write` in that resource client's role list. Both gateway and service must enforce the checks independently.
- A realm-wide admin string, another client's roles, identity headers or a service account subject never substitute for these requirements. No unrestricted profile access or machine impersonation is introduced.
- Catalog resource client/role/audience mappers and staff assignment do not exist by virtue of this code. Prepare exact Keycloak changes and obtain approval before applying them. No Keycloak changes were made in this foundation slice.
- Machine consumers remain deferred until a concrete caller and operation require a separate audience/caller/permission contract.

See CATALOG.md and catalog.openapi.json for planned endpoints and active-variant projection. Isolated signed-token tests and real staff/shopper gateway verification are required when adapters are implemented. Domain/use-case tests alone do not prove security enforcement.
