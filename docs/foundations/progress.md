# Progress

## Current task: product page sections (branch `feat/product-page-sections`, 2026-12-10)

Contract: `docs/foundations/contracts.md` → "Product page sections". Order: must → easy → hard.

Done (merged into `dev` and `main` locally, not pushed):
- Must: tabs Description | Specifications | Reviews (n) under the buy box, tab in the URL (`?tab=`), reusing
  `components/admin/Tabs`; the rating next to the price opens the Reviews tab.
- Easy: Similar products (same category, max 8, fetched when scrolled into view; existing `/product/all`).
- Hard: admin-editable specifications (`details.specifications`, admin row editor, demo specs + top-up).
- Hard: written reviews (title ≤100, body ≤2000 on the rating; `GET /product/{id}/reviews`, 10 per page;
  author "Asha K."; audit keeps stars + `textChanged`, never the text). Older demo stores get demo review text once.
- Efficiency: reviews list = 1 paged query + 1 batched name lookup that reads only `name` (no N+1, no user
  documents loaded); the reviews request fires only when the Reviews tab opens.
- Real CC0 demo photos (`feat/demo-photos`) are in too, and the flaky marketing delivery-log test fix (fixtures
  were older than the outbox's 30-day TTL). Full backend suite 903/903, frontend 320/320, build green.

Open:
- Not browser-checked: reviews list on the rebuilt stack, admin specifications editor.
- No moderation: an admin cannot hide a review yet; no report/helpful votes/photos.
- CSV import/export does not carry specifications (import keeps them).
- Demo top-up refills cleared specs on demo products at every start (same as galleries).
- Reviews cache (`mine`) is not cleared on logout, like product details.

Next: push `dev` and `main` (ask first).
