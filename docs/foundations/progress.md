# Progress

**Goal:** a fresh or wiped local stack shows a usable store (branch `feat/dev-demo-catalog`).

**Done**
- `DemoCatalog` (backend, product module): at startup, if `app.products.demo-catalog` is true and the default
  store has no products, creates 3 categories and 12 products through `CategoryService` / `ProductService`
  (validation, quotas and audit apply; audited as `SYSTEM`). Images are PNG gradients drawn without fonts,
  so the font-less Alpine JRE can render them and no image files or licences live in the repo.
- Flag `DEMO_CATALOG` defaults to false; only `docker-compose.yml` sets it (`${DEMO_CATALOG:-true}`). k8s never does.
- Tests: `DemoCatalogIntegrationTest` (off by default, seeds with servable images, idempotent, audited).
- Docs: README, `.env.example`, `docs/cicd/QUICK_START.md`.

**Next:** (full suite green, 855 tests; committed) rebuild the stack (`secrun projects/6pack/root -- docker compose up -d --build`)
→ check the storefront in a browser → merge into `dev`.
