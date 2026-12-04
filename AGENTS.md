# Catalog working agreement

- Read README.md and docs/PLAN.md before changes. In the integrated workspace also read platform/AGENTS.md, platform/skills/rnc-backend-engineering/SKILL.md and platform/docs/PROJECT_PLAN.md. Standalone builds must not need sibling source.
- Domain/application remain framework-free. Input/output ports express use cases; adapters and configuration own HTTP, persistence, security and transactions. Preserve service-owned catalog data and independent JWT enforcement when adapters are introduced.
- Confirmed scope: product variants, public published browsing and initial INR prices. SKU/options identify variants; preserve existing SKU ownership and never infer stock. Location-based currency selection/conversion is future work, never a relabeling of stored amounts.
- Keep readable SOLID/OOP/KISS/YAGNI code, immutable boundaries and proportionate correctness/recovery. No speculative infrastructure or shared framework.
- Update this local plan and the integration ledger after coherent changes. Report only executed checks. Ask before any Keycloak change. Preserve existing data volumes and profile security.
- Development uses manual Maven checks and later local Docker/source reload. Do not add CI/CD, registry helpers, image/artifact publication or deployment scaffolding.
- This real service gets a matching public RaabadiNCode/catalog-service source repository under the standing workspace instruction. Review source/exclusions, link origin, commit/push and verify; record access blockers. No secrets or invented license.
