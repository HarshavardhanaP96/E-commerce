# Progress

## Current task: product galleries and verified-buyer ratings (branch `feat/gallery-ratings`, 2026-12-10)

Contract: `docs/foundations/contracts.md` → "Product gallery and ratings".

Done (merged into `feat/gallery-ratings`, not yet into `dev`):
- Uploads are re-encoded to 1600/960/480 px (JPEG q0.82, PNG when transparent, WEBP as-is), 40 MP guard,
  served with a one-year immutable cache. Gallery limit 5 → 10.
- Demo catalog: 5–10 generated gallery images per demo product; older demo stores are topped up on start.
- Ratings: `product_ratings` (one per user per product), counters on the product (count, sum, stars[5]) updated
  atomically; only buyers with a paid, non-refunded order may rate; `PRODUCT_RATED` audited; demo ratings seeded.
- Storefront: product gallery carousel (4.5 s autoplay, pauses on hover/focus/touch/hidden, none under reduced
  motion), card rating row and hover image cycling, srcset on resized images, ratings section with histogram and
  star input, optimistic rating update.
- Admin audit filter lists `PRODUCT_RATED`.

Checked: frontend 300 tests, lint, build; Docker stack rebuilt and the home page, product page and mobile checked
in the browser (autoplay, srcset, ratings, no console errors).

Open:
- Home/search cards keep the old average until their list refetches (no tag invalidation, saves a GET).
- An admin product edit re-saves the whole document and could overwrite a concurrent counter change; `recount` repairs.
- Ratings of erased users are kept.
- Card main photos uploaded before this change have no smaller sizes (no srcset) until re-uploaded.

Next: merge `feat/gallery-ratings` into `dev` (ask first), then push (ask first).
