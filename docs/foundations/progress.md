# Progress

## Current task: product page sections (branch `feat/product-page-sections`, 2026-12-10)

Contract: `docs/foundations/contracts.md` → "Product page sections". Order: must → easy → hard.

Done:
- Must: tabs Description | Specifications | Reviews (n) under the buy box, tab in the URL (`?tab=`), reusing
  `components/admin/Tabs`; specs tab shows brand, SKU, category, origin, option axes, then admin specs.
- Easy: Similar products (same category, max 8, fetched when scrolled into view; existing `/product/all`).
  Browser-checked on desktop and mobile: 2 API calls on the page, no console errors.

In progress (sub-branches, agents):
- Hard: `feat/product-page-sections--specs` — admin-editable specifications (backend, admin form, demo data).
- Hard: `feat/product-page-sections--reviews` — written reviews (title/body, reviews list endpoint, UI).

Next: merge both sub-branches into `feat/product-page-sections`, wire `RatingSummary onOpen` to the Reviews tab,
run full tests, rebuild the Docker stack, browser check, then ask to merge into `dev`.
