# Progress

## Current task: product page sections (branch `feat/product-page-sections`, 2026-12-10)

Contract: `docs/foundations/contracts.md` → "Product page sections". Order: must → easy → hard.

Done (in `dev` and `main`, pushed):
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

Also: the Reviews tab is labelled "Ratings & reviews (n)" (n counts all ratings); every password field has a
show/hide toggle (`components/passwordInput.tsx`). Browser-checked: reviews list, stars → tab, admin specs editor
(validation, order, save, audit diff), password toggle.

Pending follow-ups (priority order, rough size):

| # | Item | Why | Size |
|---|---|---|---|
| 1 | Review moderation: admin can hide/unhide a review (audited) | Review text is public as soon as a buyer posts it; abusive text cannot be taken down | 1–2 h |
| 2 | Clear the reviews cache (`mine`) on logout | The next person on a shared computer could see the previous shopper's review in the form until a reload | 15 min |
| 3 | Link spec editor errors to their fields (`aria-describedby`) | Screen readers announce the invalid field but not the message | 15 min |
| 4 | Vite dev server on 5174 cannot sign in | It forwards `Origin: localhost:5174`, which CORS (5173/8081 only) rejects; dev only | 10 min |
| 5 | Specifications in CSV import/export | Bulk CSV edits skip specs (import keeps the stored ones) | 1 h |
| 6 | Demo top-up refills cleared specs on demo products at every start | Demo store only, same as galleries | 15 min or leave |
| 7 | Platform sign-in inputs are unstyled | They were plain before the password toggle too | 15 min |
| 8 | Browser-check the password toggle on store onboarding and delete-account | Same shared component as the checked pages; needs those sign-ins | 5 min |

Also not done (by choice): review reports, helpful votes and photos.

Repo housekeeping: old `.claude/worktrees/tenancy-gaps` folder; `.git/config` entries for the deleted
`feat/marketing` and `fix/marketing-browser-check` branches; an empty read-only `.git/config.lock` may reappear
after a sandboxed agent session (delete it if `git config` reports a lock).

Next: item 1, then 2–4 together.
