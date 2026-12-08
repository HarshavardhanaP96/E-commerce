# Progress

**Goal:** a more modern, engaging storefront: display typography and purposeful motion (branch `feat/store-motion`).

**Done**
- Type: store h1 up to 72px (Bricolage, opsz 96, weight 800, -0.04em); headings `text-wrap: balance`,
  paragraphs `pretty`; prices in the display face; themed `::selection` and caret.
- Motion (one focal moment, the rest feedback): hero headline rises out of a mask, copy and button follow,
  the three shelf photos are set down one after another and fan out on hover. Category chips fill with ink
  from the bottom; product cards lift, zoom the photo and turn the + on hover; cards rise in as they scroll
  into view (`animation-timeline: view()`, other browsers just show them); header and bottom-nav cart
  badges pop when the count changes; footer links get a drawn underline.
- Reduced motion: the existing global `prefers-reduced-motion` rule ends every animation at its final state.
- Checked: frontend tests, lint, build green; desktop 1280 and mobile 375 in the browser, no console errors.

**Next:** owner review in the browser → merge into `dev`.
