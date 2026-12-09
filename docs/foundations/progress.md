# Progress

**Goal:** a more modern, engaging storefront: display typography and purposeful motion.

**Done**
- Home, header, cards, footer (`feat/store-motion`): merged into `dev` and pushed as 60266d2 on 2026-12-09.
- Product page (branch `feat/product-motion`):
  - Type: name in Bricolage 800 (32 → 48px, -0.035em), price in the display face.
  - Motion: the main photo comes into focus (blur → sharp) on load and on every image or variant change
    (the image is keyed by its source); the name rises out of a mask, then brand, price, stock, buy row,
    delivery and description follow 50ms apart. Photo zooms slightly on hover; thumbnails lift; option
    chips and swatches press in; the quantity pops when it changes; the add button tilts its bag on hover.
  - Shared keyframes `focus-in` and `fade-in` live in `app.scss`; `rise`, `rise-mask` in `_home.scss`.
- Checked: tests, lint, build green; product page at 1280 and 375 in the browser, no console errors.
  Demo products have no options or extra photos, so the image-swap replay was not seen in the browser.

**Next:** owner review → merge `feat/product-motion` into `dev`.
