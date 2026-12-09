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

- Product page merged into local `dev` as 5720318 (not pushed yet).
- Icons (branch `feat/store-icons`): storefront moved from Lucide to Phosphor (react-icons `pi`, already
  installed). Outline everywhere; the active bottom-nav tab shows the filled icon with a short pop.
  Admin and platform console still use Lucide on purpose (separate "ink console" look).
  Owner picked the main icons: Storefront (home), bold magnifying glass (search, also in the search
  fields), simple shopping cart (cart, also the add button and empty cart), user circle (sign in and account).
  Checked: tests, lint, build green; home and cart at 375, product page at 1280.

**Next:** owner review → merge `feat/store-icons` into `dev` → push `dev`.
