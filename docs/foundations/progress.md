# Progress

## Current task: real demo photos (branch `feat/demo-photos`, 2026-12-10)

Done:
- 70 CC0 photos from Openverse (StockSnap, Rawpixel, Flickr, WordPress Photos), 5–6 per demo product, 1200 px JPEG,
  in `backend/src/main/resources/demo/photos/<slug>/`, sources in `CREDITS.txt` there.
- `DemoCatalog` seeds them (photo 1 = main photo, rest = gallery, tag `demo-photos`); on startup older demo stores
  get them once. Tests: `DemoCatalogIntegrationTest` (10 green). Contract updated.
- Checked on the local Docker stack: all 12 demo products switched to real photos; home, search, product page.

Next: full backend suite green, then ask to merge `feat/demo-photos` into `dev` and push.
Note: the same commit also sits on `feat/product-page-sections` (it landed there by accident, see 551108d).

## Previous: product galleries and verified-buyer ratings — in `dev` (4d7334a), pushed 2026-12-10.
Open: home/search cards keep the old average until refetch; an admin edit could overwrite a concurrent counter
change (`recount` repairs); ratings of erased users are kept.
