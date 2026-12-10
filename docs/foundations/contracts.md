# Data Model & Interface Contracts

## Data model (MongoDB, database `Ecommerce_2024`)
Every collection except `tenants` and `platform_admins` carries `tenantId`; uniqueness (user email, product slug/sku/variant sku,
category slug, coupon code, order number, provider order id, reset token hash, coupon redemption) is per tenant.

The collection names and field names match the old Mongoose models, so existing data loads unchanged.

| Collection | Shape |
|---|---|
| `users` | `_id: string` (legacy: string ids like Firebase uids or ObjectId hex), `name`, `email` (unique), `password` (bcrypt, never serialised), `photo`, `role: "admin"\|"user"`, `gender: "male"\|"female"`, `dob: Date`, `createdAt`, `updatedAt` |
| `products` | `_id: ObjectId`, `name`, `photo` (relative path `uploads/yyyy/mm/dd/<uuid>.<ext>` or absolute URL), `price: number`, `stock: int ≥ 0`, `category` (lower-case, trimmed), `createdAt`, `updatedAt`, `countryOfOrigin?`, `lowStockThreshold?`, `sizeChart?{columns, rows, note}`, `variants?{axes[], items[{variantId, sku, options[{name,value}], price, mrp, stock, status}]}` (absent unless the product has variants; sparse unique index on `variants.items.sku`), `rev?` (bumped by every stock change) |
| `orders` | `_id`, `shippingInfo{address, city, state, country, pinCode}`, `user: string` (user id), `subtotal`, `tax`, `shippingCharges`, `discount`, `total`, `status: Processing\|Shipped\|Delivered`, `orderItems[{name, photo, price, quantity, productId, sku?, taxRate?, variantId?, variantLabel?, options?[{name,value}]}]`, `payment{provider, orderId, paymentId, status, amount, currency, paidAt, method?, failureReason?, refundedPaise?, refunds?[{providerRefundId, amount, reason, status, actor, at}]}` (new, optional; the refund fields are changed only by atomic updates, and `refundedPaise` includes refunds still in flight), `termsVersion` (new, optional: the Terms version in force when the order was placed), `createdAt`, `updatedAt`. `attribution?` `{utmSource, utmMedium, utmCampaign, utmContent, utmTerm, gclid, fbclid, fbp, fbc, gaClientId, landingPath, userAgent, sourceUrl, consent{analytics, marketing, version, at}}` (all optional but `consent`; set at checkout, erased with the account, never returned) |
| `coupons` | `_id`, `coupon` (unique code), `amount` (flat ₹ discount; a percent for PERCENT), plus the optional rule fields `type, maxDiscount, minOrderValue, startsAt, expiresAt, usageLimit, usedCount, perUserLimit, active`, and `productIds[], categories[], firstOrderOnly` (scope; absent means everything) |
| `payment_intents` (new) | `_id`, `userId`, `providerOrderId` (unique), `items[{productId, name, photo, price, quantity, variantId?, variantLabel?, options?}]`, `coupon`, `subtotal`, `tax`, `shippingCharges`, `discount`, `total`, `status: CREATED\|CONSUMED`, `createdAt` (TTL index: 24 h) |
| `consents` (new, append-only) | `_id`, `userId`, `expireAt?` (set to now + 3 years when the account is erased; a TTL index then deletes the rows), `purpose: terms\|privacy\|marketing_email\|admin_aup`, `granted`, `policyVersion`, `source: register\|reprompt\|settings`, `ipHash` (salted SHA-256), `userAgent`, `createdAt`. Never updated or deleted: a withdrawal is a new row. A user's state is the newest row per purpose |
| `audit_log` (new, append-only) | `_id`, `at` (TTL index, fixed at 365 d in `AuditDocument`), `tenantId` (the store whose log it is), `actorId?`, `actorRole: ADMIN\|USER\|ANONYMOUS\|SYSTEM\|PLATFORM_ADMIN`, `action` (see below), `entityType?`, `entityId?`, `outcome: SUCCESS\|FAILURE`, `changes[{field, before?, after?, redacted}]` (personal fields have `redacted: true` and no values), `subjectHash?` (salted hash of an attempted login email), `requestId?`, `ipHash`, `userAgent`. Never updated or deleted by the app |
| `email_verification_tokens` (new) | `_id`, `userId`, `tokenHash` (SHA-256, unique), `expiresAt` (TTL index, 24 h) |
| `password_reset_tokens` (new) | `_id`, `userId`, `tokenHash` (SHA-256), `expiresAt` (TTL index), `used` |
| `daily_sales` (new, analytics step 2) | `_id`, `tenantId`, `day` (store-local `YYYY-MM-DD`), `currency`, `timeZone`, `orders`, `grossRevenue`, `refunds`, `netRevenue`, `discount`, `tax`, `units`, `newCustomers`, `computedAt`; unique (`tenantId`, `currency`, `day`). Counts and sums only, no customer data. Days with no orders and no refunds have no row |
| `daily_sales_state` (new) | `_id`, `tenantId`, `key` (= tenantId, unique), `through` (last complete day), `timeZone`, `computedAt` |
| `marketing_integrations` (new, marketing phase 1, ADR-028) | `_id`, `tenantId`, `provider` (Google or Meta), `browser{ga4MeasurementId?, adsConversionId?, adsPurchaseLabel?, gtmContainerId?}` (Google) or `browser{pixelId}` (Meta), `createdAt`, `updatedAt`; unique (`tenantId`, `provider`). A row exists only while at least one ID is set, so a store with no row for a provider is `NOT_CONNECTED`. Public IDs only; secrets, feed token, outbox and daily spend come in later phases (design spec §5). Phase 3 adds `server{enabled, testEventCode?}`, `secrets{server{keyId, iv, ciphertext}}` (AES-256-GCM, ADR-029; never returned or exported), `lastError?{at, code, message}`, `lastSuccessAt?` |
| `marketing_settings` (new, marketing phase 2) | `_id` (= `tenantId`, so one row per store), `tenantId`, `feedEnabled`, `feedToken` (32 random bytes, URL-safe base64 without padding; created on the first enable, kept while the feed is off, replaced by "New URL"), `updatedAt`. The token is a credential: it never appears in audit entries, logs, traces, error messages or the offboarding export (`TenantExport` leaves the field out). Purged with the store |
| `marketing_outbox` (new, marketing phase 3) | `_id`, `tenantId`, `provider` (META\|GOOGLE), `eventId` (= order `_id`), `eventName` ("purchase"), `orderId`, `orderNumber`, `status` PENDING\|SENDING\|SENT\|FAILED\|SKIPPED, `attempts`, `nextAttemptAt`, `leaseUntil?`, `claimToken?`, `error?` (delivery code), `createdAt` (TTL 30 d), `updatedAt`; unique (`tenantId`, `provider`, `eventId`). No personal data: the payload is built from the order when sent. Not exported; purged with the store |

Pricing rule (store rules from `StoreConfig`, ADR-023): `subtotal = Σ price×qty`, `shipping = subtotal > freeShippingAbove ? 0 : shippingFee` (platform default 1000 / 200), `tax = Σ per rate round(group × rate)` with the store's `defaultTaxRate` (platform default 18) for products without their own rate, stamped on each order line at checkout,
`discount = min(coupon.amount, subtotal)`, `total = subtotal + tax + shipping − discount`.

## Interfaces (REST, base `/api/v1`, JSON unless noted)
Auth: `Authorization: Bearer <jwt>`. 🔓 means public, 👤 means any logged-in user, 🛡 means admin.

### User — `/user`
| Method & path | Auth | Request | Response |
|---|---|---|---|
| `POST /register` | 🔓 | multipart: name, email, password (≥8), gender?, dob (yyyy-mm-dd), photo?, `acceptTerms=true` (required), `marketingOptIn?` | 201 `{success, message, token, user}`. 400 if under 18 or `acceptTerms` isn't true. Records terms, privacy and marketing consents |
| `POST /login` | 🔓 (rate-limited) | `{email, password}` | `{success, message, token, user}`. 403 if the account is suspended (checked after the password, so status can't be probed). A successful login stamps `lastLoginAt` |
| `POST /forgot-password` | 🔓 (rate-limited) | `{email}` | always 200 `{success, message}` (no account enumeration) |
| `POST /reset-password` | 🔓 | `{token, password}` | `{success, message}` |
| `POST /verify-email` | 🔓 (rate-limited) | `{token}` | `{success, message}`. 400 if the link is unknown, used or older than 24 h. Sets `emailVerified` |
| `POST /me/verify-email/resend` | 👤 (rate-limited) | — | `{success, message}`. Sends a fresh link and retires the old one; says so and sends nothing if the email is already verified |
| `GET /me` | 👤 | — | `{success, user}`. 403 if suspended |
| `PUT /me` | 👤 | `{name?, phone?, locale?}` (blank or omitted keeps the current value; phone is 10–13 digits, optional `+`; locale like `en` or `en-IN`) | `{success, message, user}`. 400 on invalid values |
| `GET /me/addresses` | 👤 | — | `{success, addresses}` |
| `POST /me/addresses` | 👤 | `{label?, name, phone, line1, line2?, city, state, country, pinCode (4–10 digits), isDefault}` | 201 `{success, message, address}`. 409 beyond 10 addresses, 400 invalid |
| `PUT /me/addresses/{addressId}` | 👤 | same body, replaces the address | `{success, message, address}`. 404 unknown id |
| `DELETE /me/addresses/{addressId}` | 👤 | — | `{success, message}`. 404 unknown id. Deleting the default promotes the first remaining address |
| `DELETE /me` | 👤 | `{password}` | `{success, message}`. 403 wrong password, 400 for admins, 409 while any order isn't delivered. Deletes the photo and the user, then strips street address and PIN code from their orders |
| `GET /all` | 🛡 | `?role=&gender=` | `{success, users}` |
| `GET /{id}` | 🛡 | — | `{success, user}` |
| `PUT /{id}` | 🛡 | `{role?, status?}` (`status` is `active\|suspended`; at least one is required) | `{success, message}`. 400 if you suspend yourself |
| `DELETE /{id}` | 🛡 | — | `{success, message}` (400 if deleting yourself, 409 while the user has undelivered orders). Same erasure as `DELETE /me` |

`user = {_id, name, email, photo, role, gender?, dob, age, createdAt, phone?, locale?, emailVerified, status, lastLoginAt?}` (`gender` is optional since the consent work; `status` is `ACTIVE` or `SUSPENDED`, defaulting to `ACTIVE` for older users; `emailVerified` becomes true when the link emailed at registration is followed; registration sends it, a mail failure never fails the registration, and nothing is blocked while it is false)

**Suspended or deleted accounts are cut off on every request, not only at login.** A filter checks each authenticated request against the account (cached for 15 s per instance, and cleared at once on the instance that made the change). A suspended user's existing token gets 403 `Your account is suspended`; a deleted user's gets 401. Reactivating restores the same token. A role change still applies only from the next login, because the role is read from the token.

`address = {id, label?, name, phone, line1, line2?, city, state, country, pinCode, isDefault}`. A user has at most 10, and exactly one is the default whenever any exist. Addresses are never part of `user`; only their owner can read them, through `/me/addresses`.

### Product — `/product`
| Method & path | Auth | Request | Response |
|---|---|---|---|
| `GET /latest` | 🔓 | — | `{success, products}` (5 newest public) |
| `GET /categories` | 🔓 | — | `{success, categories}` (distinct category strings of public products) |
| `GET /options` | 🔓 | — | `{success, options:[{name, type: TEXT\|COLOUR, values:[{label, hex}]}]}` (option names and values of public products with variants, for search filters) |
| `GET /all` | 🔓 | `?search=&price=&category=&sort=asc\|dsc&page=&option=Name:Value` (`option` repeatable, up to 3; one sellable in-stock variant must match all of them; malformed is 400) | `{success, products, totalPage}` |
| `GET /{id}` | 🔓 | — | `{success, product}` (any status, so admin edit and direct links work) |
| `GET /admin-products` | 🛡 | — | `{success, products}` (every status) |
| `POST /new` | 🛡 | multipart: name, price, stock, category, photo, plus the optional catalogue fields below | 201 `{success, message, product}`. 409 on duplicate `sku`/`slug`, 400 on invalid fields |
| `PUT /{id}` | 🛡 | multipart: any of name, price, stock, category, photo and the optional catalogue fields. Omitted or blank means keep the current value. On a product with variants, `price` and `stock` are ignored (derived from the variants) | `{success, message, product}` |
| `PUT /{id}/variants` | 🛡 | JSON `{axes:[{name, type: text\|colour, values:[{label, hex?, images?}]}], variants:[{id?, sku?, options:[{name, value}], price, mrp?, stock?, status?: ACTIVE\|DISABLED}]}`. Full replace; `{axes:[], variants:[]}` removes variants. 403 while `app.products.variants-enabled` is off | `{success, message, product}`. 400 invalid, 404 unknown product, 409 duplicate SKU or concurrent change |
| `PUT /{id}/size-chart` | 🛡 | JSON `{columns:[≤8], rows:[[cell…]] (≤30, one cell per column), note?}`; empty columns and rows remove it | `{success, message, product}`. 400 invalid |
| `GET /low-stock` | 🛡 | — | `{success, alerts:[{productId, name, photo, variantId, label, sku, stock, threshold, out}]}`: public products without variants, and active variants, at or below their threshold, emptiest first |
| `GET /export` | 🛡 | — | `text/csv` attachment (UTF-8 with BOM): `product_id,product_name,variant_id,variant,sku,price,mrp,stock,status,low_stock_threshold`, one row per product without variants and per variant. Text starting with `= + - @` is prefixed with `'` |
| `POST /import` | 🛡 | multipart `file` (CSV ≤1 MB, ≤5000 rows), `?dryRun=true` (default) | `{success, applied, changes:[{line, productId, product, variant, changes:[…]}], unchanged}`. Rows match on `product_id`+`variant_id`, or `sku`; blank cells keep values; edits price, mrp, stock, status, low_stock_threshold of existing lines only. Any bad row → 400 `{success:false, message, errors:[{line, message}]}` and nothing is written |
| `PATCH /{id}/variants/{variantId}/stock` | 🛡 | JSON `{delta}` or `{set}` (exactly one) | `{success, message, product}`. 409 if the result would be negative, 404 unknown variant |
| `DELETE /{id}` | 🛡 | — | `{success, message}` |

`product = {_id, name, photo, price, stock, category, createdAt, slug, sku, description, brand, mrp, taxRate, hsn, status, tags, images, categoryId, countryOfOrigin, lowStockThreshold (null = store default), lowStockAt (effective), sizeChart:{columns, rows, note}|null, variants:{axes:[{name, type: TEXT\|COLOUR, values:[{label, hex, images}]}], items:[{id, sku, label, options:[{name, value}], price, mrp, stock, status}]}}`.
A product without variants has `variants:{axes:[], items:[]}`. With variants, `price` is the lowest sellable variant price and `stock` the sum of variant stock; both are kept in step by every stock change. Limits: 3 axes, 20 values per axis, 100 variants; option names cannot contain `:`; colour images must be paths from the product's own gallery. Blank variant SKUs are generated (`<product sku or slug>-<VALUES>`); SKUs are unique across all products and variants.
The new fields are optional (null or empty for older products; `status` defaults to `ACTIVE`).

Optional catalogue fields on `POST /new` and `PUT /{id}`:
`slug` (≤80, generated from the name if absent, made unique with `-2`, `-3`…; an explicit duplicate is 409),
`sku` (≤60, unique, blank means none), `description` (≤5000), `brand` (≤60), `mrp` (0–10,000,000 and not below `price`),
`taxRate` (0–100), `hsn` (4–8 digits), `status` (`DRAFT|ACTIVE|ARCHIVED`, case-insensitive),
`tags` (comma separated, lower-cased and de-duplicated, ≤20 of ≤30 characters), `categoryId` (must exist),
`countryOfOrigin` (≤56), `lowStockThreshold` (0–1,000,000), `images` (repeatable file part, ≤5; sending any replaces the whole gallery).
`DRAFT` and `ARCHIVED` products are left out of `/latest`, `/all`, `/categories` and cannot be bought (checkout treats them as missing).

### Category — `/category`
| Method & path | Auth | Request | Response |
|---|---|---|---|
| `GET /` | 🔓 | — | `{success, categories}` |
| `POST /new` | 🛡 | multipart: name, parentId?, image? | 201 `{success, message, category}`. 400 if `parentId` doesn't exist |
| `PUT /{id}` | 🛡 | multipart: any of name, parentId, image | `{success, message, category}`. 400 if the new parent would create a cycle (including itself) |
| `DELETE /{id}` | 🛡 | — | `{success, message}`. 409 if it has sub-categories or products |

`category = {_id, name, slug, parentId, image, createdAt}`. The slug is generated from the name when created and never changes.

### Order — `/order`
| Method & path | Auth | Request | Response |
|---|---|---|---|
| `POST /checkout` | 👤 | `{items:[{productId, variantId?, quantity}], coupon?, attribution?}` (`attribution`: see Marketing server events; bad values are dropped, never a 400). `variantId` is required for a product with variants and rejected (400) for one without; the same product in two variants is two lines; a disabled or deleted variant is 400, a sold-out one 409 | 201 `{success, checkout:{providerOrderId, provider, key, amount (paise), currency, subtotal, tax, shippingCharges, discount, total}}`. 403 if the user hasn't accepted the current Terms (checked before any money moves) |
| `POST /new` | 👤 | `{providerOrderId, paymentId, signature, shippingInfo:{address, city, state, country, pinCode, name?, phone?}, billingInfo?:{same shape}, notes?}` (`phone` is 10–13 digits with an optional `+`; `notes` ≤ 500) | 201 `{success, message, orderId}`. When `country` is India the state must be an Indian state or union territory (any common spelling or code) and is stored under its official name, else 400 `shippingInfo.state: not an Indian state or union territory` (or `billingInfo.state`); other countries keep the typed text. 400 on invalid input, and the payment intent is **not** consumed, so the customer can fix it and retry |
| `GET /my` | 👤 | — | `{success, orders}` (own orders only) |
| `GET /all` | 🛡 | `?status=` | `{success, orders}` (`user` is `{_id, name}`) |
| `POST /quote` | 🔓 (a valid token adds the caller's coupon limits and first-order check) | `{items:[{productId, variantId?, quantity}], coupon?}` | `{success, quote:{subtotal, tax, shippingCharges, discount, total}}`. Prices the cart exactly as `/checkout` does but opens no payment and reserves nothing. 400 with the coupon's reason; 409 if an item is out of stock. The cart page uses it |
| `GET /{id}` | 👤 owner or 🛡 | — | `{success, order}` |
| `GET /{id}/invoice` | 👤 owner or 🛡 | — | `{success, invoice}`. 404 for anyone else |
| `POST /{id}/refund` | 🛡 | `{amount?, reason}` (`amount` in rupees > 0, omit to refund everything left; `reason` required, ≤ 200, shown to the customer) | `{success, message, payment}`. 400 over the refundable amount; 409 if already fully refunded, if the order has no online payment, if it was paid through another provider than the active one, or if another refund on it is in flight; 502 if the provider refuses or is down (the amount is released and can be retried) |
| `PUT /{id}` | 🛡 | — | `{success, message, status}` (advances the status and records the acting admin and time in `statusHistory`; a Delivered order is left alone, with no new entry) |
| `DELETE /{id}` | 🛡 | — | `{success, message}` |

`order = {_id, orderNumber?, user:{_id,name}, shippingInfo, billingInfo?, customer?:{name,email,phone}, orderItems:[{productId,name,photo,price,quantity,sku?,taxRate?,variantId?,variantLabel?,options:[{name,value}]}], subtotal, tax, shippingCharges, discount, total, status, statusHistory:[{status,at,actor}], couponCode?, notes?, payment?:{provider,status,amount,currency,paidAt,method?,refunded,refunds:[{amount,reason,status,at}],failureReason?}, createdAt}`.
`orderNumber` looks like `ORD-20261017-K7M3QX`, where `ORD` is the store's order prefix (Store settings, default `ORD`); the invoice number is `INV-` plus everything after the prefix. Provider order and payment ids are never returned. Orders placed before these fields existed omit them (`statusHistory` is `[]`). `customer` is a snapshot of the buyer's name, email and phone at purchase time.

`payment.status` is `PAID`, `PARTIALLY_REFUNDED` or `REFUNDED`. `method` is how the customer paid as reported by the provider (`upi`, `card`, …) and is absent if the provider could not be asked at the time. `refunded` is rupees returned or being returned. `failureReason` (admins only) says why the last refund attempt failed and clears on the next success.

`invoice = {number, date, orderNumber?, seller:{name,address?,gstin?,state?,email?,phone?}, buyer?:{name,email,phone}, billTo, shipTo, lines:[{description,sku?,quantity,unitPrice,amount,taxRate}], taxSummary:[{rate,taxableValue,cgst,sgst,igst}], subtotal, discount, shippingCharges, tax, total, paymentMethod?, paymentStatus?, refunded}`. It is computed from the order on every call and never stored. `number` is `INV-` plus the order number's suffix. The tax summary has one row per rate, rounded to whole rupees exactly as the order was priced, so the rows add up to `tax`. `seller` is the store's own details: name = storefront `legalName` else the store name; address, email, phone from `storefront`; `gstin` and `state` from the store's `invoice` settings. Only the default store falls back to `INVOICE_SELLER_*` for fields it has not set; other stores never print the platform's seller. When the bill-to state (billing address, else shipping) equals the seller's `state` (case-insensitive) each rate's tax is split into equal `cgst` and `sgst`, otherwise it is all `igst`. An erased account's invoice has no `buyer`.

Pricing: tax is computed per product `taxRate` (else the store's default rate, platform default 18%), rounded to whole rupees per rate group. A cart where every item uses the default 18% is taxed exactly as before.

### Payment / coupons — `/payment`
| Method & path | Auth | Request | Response |
|---|---|---|---|
| `GET /discount` | 🔓 (a valid token adds the caller's per-customer limit) | `?coupon=CODE&subtotal=` (`subtotal` is optional; a percent coupon previews as ₹0 without it). Kept for old clients; use `POST /order/quote`, which knows what is in the cart | `{success, discount}`. A coupon limited to some items is refused here with `This coupon only applies to selected items`, and "first order only" is not checked (checkout always does). 400 with the reason: `Invalid coupon`, `This coupon is not active`, `This coupon is not valid yet`, `This coupon has expired`, `This coupon's usage limit has been reached`, `You have already used this coupon`, `Minimum order value for this coupon is ₹N` |
| `GET /coupon/all` | 🛡 | — | `{success, coupons}` |
| `POST /coupon/new` | 🛡 | `{coupon, amount, type? (FLAT\|PERCENT), maxDiscount? (percent only), minOrderValue?, startsAt?, expiresAt?, usageLimit?, perUserLimit?, active?, productIds? (≤ 50), categories? (≤ 50), firstOrderOnly?}` (ISO-8601 instants). A body with only `coupon` and `amount` still creates an always-active flat coupon | 201 `{success, message, coupon}`. 400 for a percent over 100, `maxDiscount` on a flat coupon, `startsAt` not before `expiresAt`, an expiry in the past, or a limit under 1. 409 if the code exists |
| `PUT /coupon/{id}` | 🛡 | any of `amount, maxDiscount, minOrderValue, startsAt, expiresAt, usageLimit, perUserLimit, active, productIds, categories, firstOrderOnly` (omitted means keep, and an empty `productIds` or `categories` list clears that scope; `type` and the code cannot change) | `{success, message, coupon}`. 404 unknown id |
| `DELETE /coupon/{id}` | 🛡 | — | `{success, message}` |

`coupon = {_id, coupon, amount, type, maxDiscount?, minOrderValue?, startsAt?, expiresAt?, usageLimit?, usedCount, perUserLimit?, active, status, productIds, categories, firstOrderOnly}`. `amount` is rupees for FLAT and a percent for PERCENT. `status` is one of `active | scheduled | expired | exhausted | inactive`.
**Scope.** With `productIds` and/or `categories` set, only matching cart lines are discounted: a percent coupon takes its percentage of their total, a flat one is capped at it, and a cart with no matching line is refused with `This coupon doesn't apply to the items in your cart`. A line matches if its product id is listed or its category (stored trimmed and lower-case, as are the values here) is listed. `minOrderValue` still looks at the whole cart. `firstOrderOnly` refuses customers who already have any order (`This coupon is only for your first order`); an anonymous quote can't tell, so checkout is where it is enforced. Product ids are not checked to exist when the coupon is saved.
A use is counted when the order is created, so a limited coupon can be used more than `usageLimit` times by the number of checkouts that were open at the same moment; new checkouts are refused once the limit is reached. Deleting or cancelling an order does not return a use.

Removed: `POST /payment/create-order` and `POST /payment/verify`. They're replaced by `/order/checkout` and `/order/new` (ADR-009).

### Legal & consent
| Method & path | Auth | Request | Response |
|---|---|---|---|
| `GET /legal/versions` | 🔓 | — | `{success, versions:{terms, privacy, admin_aup}}` |
| `GET /reference/indian-states` | 🔓 | — | `{success, states:[{code, name, unionTerritory, aliases}]}` (`aliases`: the older codes and spellings also accepted, e.g. Odisha `["OR", "Orissa"]`): the 36 states and union territories, by name, for the checkout and store-settings dropdowns |
| `GET /consent/me` | 👤 | — | `{success, consents:{<purpose>:{granted, version, at}}, pending:[purpose], history:[{purpose, granted, version, source, at}]}`. `pending` lists the required policies not yet accepted at the current version; the SPA blocks with a prompt while it's non-empty |
| `POST /consent` | 👤 | `{purpose, granted, source: reprompt\|settings}` | same as `GET /consent/me`. 400 for withdrawing terms or privacy (delete the account instead), for a non-admin granting `admin_aup`, and for withdrawing `admin_aup` |

### Audit — `/admin/audit`
| Method & path | Auth | Request | Response |
|---|---|---|---|
| `GET /admin/audit` | 🛡 | `?entityType=&entityId=&actorId=&action=&outcome=success\|failure&from=&to=&page=&limit=` (`from`/`to` are ISO-8601 date-times, e.g. `2026-10-18T00:00:00Z`, not bare dates; `limit` is entries per page, 1–100, default 100) | `{success, entries: [{_id, at, actorId?, actorRole, action, entityType?, entityId?, outcome, changes: [{field, before?, after?, redacted}], requestId?}], totalPage, total}`, newest first. 400 for an unknown `action`, `outcome` or malformed date. `ipHash`, `subjectHash` and `userAgent` are not returned |

`action` is one of: `PRODUCT_CREATED/UPDATED/DELETED`, `CATEGORY_CREATED/UPDATED/DELETED`, `COUPON_CREATED/UPDATED/DELETED`,
`ORDER_PLACED`, `ORDER_STATUS_CHANGED`, `ORDER_DELETED`, `ORDER_REFUNDED`, `USER_REGISTERED`, `USER_ROLE_CHANGED`, `USER_STATUS_CHANGED`,
`USER_ERASED`, `ACCOUNT_DELETED_SELF`, `PROFILE_UPDATED`, `ADDRESS_ADDED/UPDATED/DELETED`, `LOGIN_SUCCEEDED`,
`LOGIN_FAILED`, `LOGIN_BLOCKED_SUSPENDED`, `PASSWORD_RESET_REQUESTED`, `PASSWORD_RESET_COMPLETED`, `EMAIL_VERIFIED`, `CONSENT_CHANGED`,
`TENANT_CREATED`, `TENANT_UPDATED`, `TENANT_STATUS_CHANGED`, `TENANT_EXPORTED`, `TENANT_PURGED`, `STORE_SETTINGS_UPDATED`,
`ANALYTICS_EXPORTED`, `INTEGRATION_UPDATED`, `INTEGRATION_DISCONNECTED`, `INTEGRATION_TESTED`. Only successful refunds are recorded as `ORDER_REFUNDED`; a failed one is kept on the order
(`payment.failureReason`), not in the log.

Product-variant writes (`replaceVariants`, `adjustVariantStock`) are audited as `PRODUCT_UPDATED`, with `variantPrices`
and `variantStocks` (maps keyed by SKU) in the change set. Registration consents are not duplicated into the audit
log; the `consents` ledger is the proof. "Who failed to log in as X" is answerable only for existing accounts, by
searching on the account's record id: the attempted-email hash (`subjectHash`) is not returned or searchable.

Admin endpoints (every route a JWT with role ADMIN reaches, except `/user/me/**`, `/consent/**` and `/legal/**`)
return **403** until the admin has accepted the current acceptable-use agreement (`POST /consent` with
`purpose=admin_aup`).

### Tenant — `/tenant` and `/platform`
Every request outside `/`, `/actuator/**`, `/api-docs/**`, `/swagger-ui/**` and `/api/v1/platform/**` belongs to the tenant
whose domain it arrived on (`X-Forwarded-Host`). An unknown host is 404 `Store not found` once there are two or more tenants
(with exactly one, every host maps to it); a suspended tenant is 403 `This store is currently unavailable`. Tokens carry a
`tid` claim and work only on that tenant's domains; tokens from before tenancy work on the default tenant only.

| Method & path | Auth | Request | Response |
|---|---|---|---|
| `GET /tenant/config` | 🔓 | — | `{success, tenant:{slug, name, theme, locale, currency, storefront:{logoUrl?, legalName?, address?, email?, phone?, grievanceOfficer?, grievanceEmail?}, features:{variants}, commerce:{shippingFee, freeShippingAbove, defaultTaxRate, minimumAge}, timeZone, marketing?:{tags:{ga4, adsId, adsPurchaseLabel, gtm, metaPixel}}}}`. `features`, `commerce` and `timeZone` are the effective values (the store's own, else the platform default). `marketing` is present only when the store's `marketing` switch is on and at least one tag ID is set; otherwise the key is absent. It holds public IDs only, never a secret |
| `GET /store/settings` | 🛡 | — | `{success, type, settings:{commerce:{shippingFee, freeShippingAbove, defaultTaxRate, maxCouponAmount, minimumAge, stuckOrderDays, orderPrefix}, catalog:{pageSize, lowStockThreshold}, invoice:{gstin, state}, regional:{timeZone}, storefront:{…}}, effective:{shippingFee, freeShippingAbove, defaultTaxRate, maxCouponAmount, minimumAge, pageSize, lowStockThreshold, timeZone, stuckOrderDays, orderPrefix}, defaults:{same keys}}`. `defaults` is what each rule returns to when cleared. `settings` holds only the store's own values (null = platform default `app.store.defaults.*`). `type` is the store type (ADR-030), shown on the page header. Call budget: 1 on load, 1 per tab save |
| `PUT /store/settings` | 🛡 | any of `commerce, catalog, invoice, regional, storefront`; a group sent replaces the store's previous one, a group left out is kept, a null field returns to the platform default | same as GET. 400 out of range (shipping 0–1,000,000, free-shipping level 0–10,000,000, GST 0–100, coupon cap 1–10,000,000, minimum age 18–100, stuck-order days 1–60 (platform default `STORE_STUCK_ORDER_DAYS`, 3; Analytics → Orders flags orders still Processing after it), order prefix 1–6 letters or digits (saved upper-case), page size 1–100, low-stock 0–1,000,000), unknown time zone, malformed GSTIN, `invoice.state` not an Indian state or union territory (stored under its official name), invalid storefront email/URL. Audited as `STORE_SETTINGS_UPDATED` in the store's log |
| `POST /platform/login` | 🔓 (rate-limited) | `{email, password}` | `{success, message, token}`. Platform credentials only; the token has role `PLATFORM_ADMIN` and no tenant |
| `GET /platform/tenants` | 🏛 | — | `{success, tenants}`; every tenant view carries `type`. The console's store list makes this 1 call and searches, filters and sorts in the browser |
| `GET /platform/tenants/{id}` | 🏛 | — | `{success, tenant, settings, usage:{products, uploadBytes}\|null, defaults:{features:{variants, marketing}, limits:{products, uploadBytes, requestsPerMinute}}}`. `settings` is the owner's own `StoreSettings` (read-only here); `usage` is counted inside that store's context and is null if counting fails; `defaults` are the platform values a store follows when it sets none. The workspace makes 2 calls on Overview when opened from the list (this + recent audit), +1 on a deep link (the list, to resolve the slug), 1 per save or status move |
| `GET /platform/store-types` | 🏛 | — | `{success, types:[{key, label, description, features, settings}]}` in the order General, Fashion, Grocery, Electronics (ADR-030). The onboarding page makes this 1 call (cached an hour) and 1 per create |
| `POST /platform/tenants` | 🏛 | `{slug, name, domains[1..20], type?, theme?, locale?, currency?, legal?, payment?, mail?, storefront?, features?, limits?, trial?, admin?:{name,email,password}}`. `type` is `GENERAL` (default), `FASHION`, `GROCERY` or `ELECTRONICS` in any case; its preset is written once as the store's own features and settings, and an explicit `features` entry wins over it; unknown → 400 `type: unknown store type`. With `trial: true` the store starts as `TRIAL` with `trialEndsAt` = now + `TENANT_TRIAL_LENGTH` (14 days) | 201 `{success, message, tenant}`. 400 invalid slug/domain/theme token/URL/email, 409 slug or domain already used. With `admin`, the first administrator of that tenant is created (and the tenant removed again if that fails) |
| `PUT /platform/tenants/{id}` | 🏛 | any of `name, domains, type, theme, locale, currency, legal, payment, mail, storefront, features` (omitted keeps; a nested object replaces the previous one). `limits: {products?, uploadBytes?, requestsPerMinute?}` sets the store's own limits (null or omitted field = platform default `TENANT_MAX_PRODUCTS` 5000, `TENANT_MAX_UPLOADS` 2GB, `TENANT_REQUESTS_PER_MINUTE` 600; non-positive is 400). `features` maps a switch (`variants`, `marketing`) to true/false; `{}` returns all to the platform default (`app.features.defaults`); an unknown name is 400. `type` changes the label only and never re-applies a preset | `{success, message, tenant}` (`tenant.features` holds only the store's own switches) |
| `POST /platform/tenants/{id}/suspend` / `/activate` / `/cancel` | 🏛 | — | `{success, message, tenant}`. `activate` also ends a trial. `cancel` (the owner is leaving) closes the store like `suspend`; it can be activated again or offboarded. The default tenant cannot be suspended or cancelled |
| Tenant statuses | | | `TRIAL` and `ACTIVE` serve the storefront; `SUSPENDED`, `CANCELLED`, `SCHEDULED_FOR_DELETION` answer 403 "This store is currently unavailable"; `DELETED` stores have no domains (404). A trial past `trialEndsAt` is suspended by the hourly job (audited with actor `SYSTEM`) |
| `GET /platform/tenants/{id}/export` | 🏛 | — | `application/zip` download `<slug>-export.zip`: `manifest.json` (tenant, `exportedAt`, `counts` per collection, `omitted`), `<collection>.json` (Mongo relaxed Extended JSON array) for every tenant collection except `password_reset_tokens` and `payment_intents`, `users` without `password`, and every uploaded file under its public path (`uploads/<tenantId>/…`). Audited as `TENANT_EXPORTED` |
| `POST /platform/tenants/{id}/offboard` | 🏛 | — | `{success, message, tenant}` with `status: SCHEDULED_FOR_DELETION` and `deletionDueAt` (now + `TENANT_DELETION_GRACE`). The storefront answers 403 from then on. 400 for the default tenant, 409 if already scheduled or deleted |
| `POST /platform/tenants/{id}/restore` | 🏛 | — | `{success, message, tenant}` back to `ACTIVE`. 409 unless scheduled for deletion. `suspend`/`activate` answer 409 for a scheduled or deleted store; `PUT` answers 409 for a deleted one |
| `GET /platform/audit` | 🏛 | query: the filters of `GET /admin/audit` plus `tenantId?`, but no `limit` (always 100 per page) | `{success, entries:[{…entry, tenantId}], totalPage}` (no `total`). Read-only, across every store's log |

🏛 = `PLATFORM_ADMIN`. Platform tokens are refused on every store endpoint (even public ones), and store tokens (admin or
customer) are refused on `/platform/**`.
`tenant.legal = {termsVersion?, privacyVersion?, adminAupVersion?}` (unset falls back to `app.legal.*`),
`tenant.payment = {provider (razorpay|fake), keyId, secretRef}` (the secret is the environment entry `TENANT_SECRET_<secretRef>`),
`tenant.mail = {baseUrl?}` (reset links; default `https://<first domain>`). A tenant other than the default with no payment account
gets 503 `Payments are not configured for this store` at checkout. Theme tokens are CSS custom properties (`--name`: value).

### Marketing — `/admin/marketing` (phase 1, ADR-028)
Store owners save the public tag IDs of their Google and Meta accounts. Every route: 🛡 tenant `ADMIN` only (the
admin-agreement 403 above applies), **404 when the store's `marketing` switch is off** (platform default off).
`{provider}` is `google` or `meta`; anything else is 404.

An integration is `{provider, status, browser, updatedAt}`. `status` is `NOT_CONNECTED` or `ACTIVE` in phase 1.
`browser` is `{ga4MeasurementId, adsConversionId, adsPurchaseLabel, gtmContainerId}` for `google` and `{pixelId}` for
`meta`; unset fields are `null`. `updatedAt` is ISO-8601 UTC, or `null` when not connected.

| Method & path | Auth | Request | Response |
|---|---|---|---|
| `GET /admin/marketing` | 🛡 | — | `{success:true, integrations:[google, meta], feed:{enabled, url}}`: always both integrations, `google` first; `feed` as in "Marketing product feed" below |
| `PUT /admin/marketing/{provider}` | 🛡 | `{browser:{…}}` with that provider's fields | `{success:true, integration}`. Values are trimmed and blank becomes `null`; all `null` deletes the store's row and returns `NOT_CONNECTED`. 400 `{success:false, message:"<field>: <reason>"}` for a value that fails its pattern, and for `adsPurchaseLabel` without `adsConversionId`. Audited as `INTEGRATION_UPDATED` |
| `DELETE /admin/marketing/{provider}` | 🛡 | — | `{success:true, integration:{provider, status:"NOT_CONNECTED", browser:{all null}, updatedAt:null}}`. Audited as `INTEGRATION_DISCONNECTED` |

ID patterns, checked before saving because the IDs are written into a `<script>` call: `ga4MeasurementId`
`^G-[A-Z0-9]{4,12}$`, `adsConversionId` `^AW-\d{6,12}$`, `adsPurchaseLabel` `^[A-Za-z0-9_-]{1,40}$`, `gtmContainerId`
`^GTM-[A-Z0-9]{4,10}$`, `pixelId` `^\d{10,20}$`.

Audit: entity type `marketing_integration`, entity id = the provider (`google`/`meta`), with a before/after diff of the
`browser` fields.

Storefront: the tags come from `GET /tenant/config` (`marketing.tags`), so the storefront makes no extra call.
Only storefront routes load tags. GA4 loads after analytics consent; Google Ads, GTM and the Meta Pixel after marketing
consent; Google Consent Mode v2 starts `denied` and is updated from the banner. Events: `view_item`, `add_to_cart`,
`begin_checkout`, `purchase` (Meta: `ViewContent`, `AddToCart`, `InitiateCheckout`, `Purchase`); the purchase event id
is the order `_id`. The admin and the storefront are one SPA behind `ecommerce-frontend/nginx.conf.template`, so the
CSP additions for the Google and Meta hosts apply to both.

**Call budgets:**

| Screen / action | Calls | Budget |
|---|---|---|
| Admin → Marketing, first load | `GET /admin/marketing` | 1 |
| Save a provider | `PUT /admin/marketing/{provider}` (returns the updated integration) | 1 |
| Disconnect a provider | `DELETE /admin/marketing/{provider}` | 1 |
| Storefront, first load | `marketing.tags` inside the existing `GET /tenant/config` | +0 |

Product feed and server events: see the next two sections. OAuth comes in phase 4.

### Marketing product feed (phase 2)
One feed per store that Google Merchant Center and the Meta catalogue both read. The admin routes follow the
Marketing rules above (🛡 tenant `ADMIN`, 404 while the store's `marketing` switch is off). `feed` is
`{enabled, url}`; `url` is `https://<store's first domain>/api/v1/feeds/<token>/products.xml` while the feed is on,
else `null` (also `null` for a store without a domain).

| Method & path | Auth | Request | Response |
|---|---|---|---|
| `PUT /admin/marketing/feed` | 🛡 | `{enabled:boolean}` | `{success:true, feed}`. The first enable creates the token; turning the feed off keeps it, so turning it on again restores the same URL. 400 `enabled: is required`. Audited as `FEED_UPDATED` when `enabled` changes |
| `POST /admin/marketing/feed/rotate` | 🛡 | — | `{success:true, feed}` with a new token; the old URL answers 404 at once. 400 `feed: enable it first` while the feed is off. Audited as `FEED_TOKEN_ROTATED` |
| `GET /feeds/{token}/products.xml` | 🔓 | optional `If-None-Match` | 200 `application/rss+xml;charset=UTF-8`, Google RSS 2.0 with the `g:` namespace, `ETag`, `Cache-Control: max-age=900, public`; 304 when `If-None-Match` matches. An empty 404 unless `marketing` is on, the feed is on and `{token}` equals the token of the store the host resolves to (constant-time compare). 429 after 60 requests a minute from one client address on one store, whatever the token |

Items: one per active variant (`g:item_group_id` = product id) or per product without variants, with `g:id` (product
id, or `<product id>-<variant id>`, the variant part hashed when the whole would pass 50 characters), `title` (name,
plus ` - <variant label>`; at most 150), `description` (HTML stripped; the name when empty; at most 5000), `link`
(`https://<domain>/product/<id>`), `g:image_link` (absolute on the store's domain: the variant's colour image, else
the product photo), `g:availability` (`in stock`/`out of stock`), `g:price` (`<amount with 2 decimals> <store
currency>`), `g:brand` (the product's brand, else the store name) and `g:condition` `new`. Only `ACTIVE` products,
oldest first, at most the store's product limit; products without an image and disabled variants are left out.
Rendered one product at a time from a cursor with a streaming XML writer, cached per store for 15 minutes; a product
change or a feed setting change drops the store's copy.

Audit: entity type `marketing_settings`, entity id `feed`. `FEED_UPDATED` holds `enabled` before/after and `feedToken`
only as "changed" (no value) when a token was created; `FEED_TOKEN_ROTATED` holds `feedToken` as "changed" only.

**Call budgets:**

| Screen / action | Calls | Budget |
|---|---|---|
| Admin → Marketing, first load | `feed` inside the existing `GET /admin/marketing` | +0 |
| Turn the feed on or off | `PUT /admin/marketing/feed` (returns `feed`) | 1 |
| New feed URL | `POST /admin/marketing/feed/rotate` (returns `feed`) | 1 |
| Copy the feed URL | — (clipboard) | 0 |
| Google / Meta fetch | `GET /feeds/{token}/products.xml`, 304 while unchanged | — |

### Marketing server events — phase 3 (ADR-029)

All routes: tenant `ADMIN` only (admin-agreement 403 applies), **404 when the store's `marketing` switch is off**, `{provider}` ∈ `google|meta` else 404.

#### Integration card (every response that returns a card: `GET /admin/marketing`, `PUT`, `DELETE`)

```json
{
  "provider": "meta",
  "status": "NOT_CONNECTED | ACTIVE | ERROR",
  "browser": { "pixelId": "123456789012345" },
  "updatedAt": "2026-10-31T10:00:00.123Z",
  "server": { "enabled": true, "hasSecret": true, "testEventCode": "TEST123", "available": true },
  "lastError": { "at": "2026-10-31T10:05:00Z", "code": "AUTH_FAILED", "message": "Meta rejected the saved secret. Create a new one and save it here." },
  "lastSuccessAt": "2026-10-31T10:00:30Z",
  "deliveries": [ { "eventId": "6720f0c2a1b2c3d4e5f60718", "orderNumber": "ORD-20261031-K7M3QX", "eventName": "purchase",
                    "status": "SENT", "attempts": 1, "createdAt": "…", "updatedAt": "…", "nextAttemptAt": null, "error": null } ]
}
```

- The Phase 1 keys and their meaning are unchanged; the four new keys are always present (in this order, after `updatedAt`).
- `server.testEventCode` is always `null` for `google`. `server.available` is `false` when the platform has no `MARKETING_KEYS`. A NOT_CONNECTED card has `server = {enabled:false, hasSecret:false, testEventCode:null, available}`, `lastError:null`, `lastSuccessAt:null`.
- `status`: `NOT_CONNECTED` when no browser ID is saved; `ERROR` when `server.enabled` and `lastError` is newer than `lastSuccessAt` (or there was no success); else `ACTIVE`.
- `deliveries`: the provider's newest 10 outbox rows, newest first (`createdAt` desc). `nextAttemptAt` only for `PENDING`, else `null`. `error` is `null` or `{code, message}`. **No email, phone, hash, IP, user agent or click ID ever appears.**
- `status` of a delivery ∈ `PENDING | SENDING | SENT | FAILED | SKIPPED`. Error codes (closed list): retried — `TIMEOUT`, `RATE_LIMITED`, `PROVIDER_DOWN`; failed at once — `AUTH_FAILED`, `REJECTED`, `SECRET_UNREADABLE`; failed after 6 attempts — `GAVE_UP`; skipped — `NO_CONSENT`, `SERVER_OFF`, `TOO_OLD`, `ORDER_GONE`. `lastError.code` is one of `AUTH_FAILED | REJECTED | SECRET_UNREADABLE | GAVE_UP`.

#### `PUT /api/v1/admin/marketing/{provider}`

Body `{browser?: {…phase 1 fields}, server?: {enabled?: boolean, secret?: string, testEventCode?: string|null}}`.

| Rule | Behaviour |
|---|---|
| neither `browser` nor `server` | 400 `browser: is required` (Phase 1 message) |
| `browser` omitted | saved IDs kept |
| `server` omitted | saved server settings (and secret) kept — a Phase 1 client never wipes them |
| `server.enabled` missing | `false` |
| `server.secret` missing or `null` | stored secret kept; a string replaces it (stripped) and clears `lastError` |
| `server.testEventCode` | Meta only (ignored for Google); `null`/blank clears it; never used on real events, only by `/test` |
| resulting browser IDs all empty (browser sent) | row deleted **including the secret** → NOT_CONNECTED (Phase 1 rule) |
| invalid browser ID | Phase 1 400 messages, checked first |

Exact 400 messages for `server`:

| Condition | Message |
|---|---|
| `enabled:true` or a `secret` while the platform has no key | `server: not available on this platform yet` |
| `enabled:true` or a `secret` without the provider's ID (saved or in this body); also `{server}` alone when nothing is saved | `server: save the Meta Pixel ID first` / `server: save the GA4 measurement ID first` |
| `secret` not `^[A-Za-z0-9_-]{16,512}$` | `server.secret: use 16-512 letters, digits, _ or -` |
| `enabled:true`, no stored and no new secret | `server.secret: is required to turn on server events` |
| `testEventCode` (Meta) not `^[A-Za-z0-9]{1,32}$` | `server.testEventCode: use 1-32 letters or digits` |

Audit `INTEGRATION_UPDATED` diff adds `serverEnabled` (values), `testEventCode` (values) and `secret` as a **redacted** change (`{field:"secret", redacted:true}`, no values — the audit UI renders it as "secret changed").

#### `POST /api/v1/admin/marketing/{provider}/test` (new)

No body. Sends one synthetic purchase with the stored secret: Meta with the saved `test_event_code`, GA4 to the debug endpoint. Never touches the outbox, `lastError` or the card status.

- 200 `{success:true, test:{ok: boolean, code: string|null, message: string}}` for any provider answer (`code` = an error code above when `ok` is false).
- 400 `server: not available on this platform yet` · `server: save the Meta Pixel ID first` / `server: save the GA4 measurement ID first` · `server.secret: save the secret first` · Meta only: `server.testEventCode: set a test event code from Events Manager first`.
- 429 `Too many test events, please wait a minute` from the 11th call in one clock minute per store (per instance).
- Audited `INTEGRATION_TESTED`, entity `marketing_integration:<provider>`, outcome `SUCCESS` when `ok`, else `FAILURE`; no changes.

#### `GET /api/v1/admin/marketing/{provider}/deliveries?page=` (new)

`page` ≥ 1 (default 1), 20 per page, newest first → 200 `{success:true, deliveries:[delivery], page, totalPage}`. Past the end → `deliveries: []`. Non-number or < 1 → 400 `page: must be a positive number`.

#### `POST /api/v1/order/checkout` gains optional `attribution`

```json
{ "items": [...], "coupon": "…",
  "attribution": { "utmSource": "…", "utmMedium": "…", "utmCampaign": "…", "utmContent": "…", "utmTerm": "…",
                   "gclid": "…", "fbclid": "…", "fbp": "fb.1.1730000000000.1098115397", "fbc": "fb.1.1730000000000.IwAR…",
                   "gaClientId": "1234567890.1730000000", "landingPath": "/product/lamp",
                   "consent": { "analytics": true, "marketing": true, "version": "2026-10-31" } } }
```

- **Never fails a checkout.** No `consent` (or a `version` not `^[A-Za-z0-9.-]{1,20}$`) → the whole attribution is dropped. Each other bad value is dropped: `utm*` stripped of control characters, blank → absent, cut to 150; `gclid`/`fbclid` `^[A-Za-z0-9_.-]{1,512}$`; `fbp` `^fb\.\d\.\d{1,15}\.\d{1,25}$`; `fbc` `^fb\.\d\.\d{1,15}\.[A-Za-z0-9_.-]{1,512}$`; `gaClientId` `^\d{1,20}\.\d{1,20}$`; `landingPath` must start with one `/`, ≤ 512.
- **Server-side consent enforcement:** `utm*`, click IDs, `fbp`/`fbc` kept only when `consent.marketing`; `gaClientId` only when `consent.analytics`; `landingPath` when either. With marketing consent the server also records the request's `User-Agent` (≤ 512) and `sourceUrl = https://<store host>/shipping`. No IP is stored.
- The server stamps `consent.at`. The response is unchanged. Order JSON (`GET /order/…`) does **not** expose `attribution`.
- Erasure (`DELETE /user/me`, admin user delete) removes `attribution` from that user's orders.

#### Call budgets

| Screen / action | Calls | Budget |
|---|---|---|
| Admin → Marketing first load (cards incl. server settings and last 10 deliveries each) | `GET /admin/marketing` | 1 |
| Save server settings | `PUT /admin/marketing/{provider}` with `{server}` (returns the card) | 1 |
| Send test event | `POST /admin/marketing/{provider}/test` | 1 |
| Older deliveries | `GET /admin/marketing/{provider}/deliveries?page=` | 1 per page |
| Checkout | `attribution` inside the existing `POST /order/checkout` | +0 |

### Dashboard — `/dashboard` (🛡, all accept `?productId=&category=&userId=`)
- `GET /stats` → `{success, stats:{count{revenue,product,user,order}, changePercent{...same}, chart{order[6], revenue[6]}, categoryCount:[{category, percent}], genderRatio{male,female}, latestTransaction:[{_id, discount, amount, quantity, status}]}}`
- `GET /pie` → `{success, charts:{orderFulfillment{processing,shipped,delivered}, productCategories:[{category, percent}], stockAvailability{inStock,outOfStock}, revenueDistribution{totalTax,totalShippingCharges,totalDiscount,totalIncome}, ageGroup{teen,adult,old}, userCategory{admin,customer}}}`
- `GET /bar` → `{success, charts:{products[6], users[6], orders[12]}}`
- `GET /products/{productId}/variants` → `{success, sales:[{variantId, label, sku, units, revenue, orders}]}` (one product's order lines grouped by variant, best sellers first; `variantId` null for sales before it had variants)
- `GET /line` → `{success, charts:{products[12], users[12], discount[12], revenue[12]}}`

Month arrays run oldest to newest and end with the current month. Buckets account for the year.

- `GET /summary?from=&to=&compare=&granularity=&basis=` (plus the scope filters) → `{success, summary:{from, to, timezone, granularity, basis, compareFrom?, compareTo?, current:{revenue, orders, averageOrderValue, units, refunds?, discount?, tax?}, previous?:{...same}, changePercent?:{revenue, orders, averageOrderValue, units}, series:[{start, revenue, orders}]}}`
  - `from`/`to`: inclusive `YYYY-MM-DD` days in the store's time zone (its Store settings, else `STORE_TIME_ZONE`, default `Asia/Kolkata`);
    default the last 30 days ending today; at most 731 days. `compare`: `previous` (default; the same number of days
    ending the day before `from`), `year` (the same days a year earlier) or `none`. `granularity`: `day`, `week`
    (Monday start) or `month`; default by length (≤ 31 days daily, ≤ 92 weekly, else monthly); at most 400 points.
    `basis`: `net` (default) or `gross`. A bad value or range is a 400.
  - **Metric definitions.** An order counts on the local day it was placed. **Gross revenue** = the sum of order
    `total`s. **Refunds** = `payment.refunds[].amount` not in status `failed`, counted on the local day each refund
    was issued (so a refund can fall in a later period than its order). **Net revenue** = gross revenue − refunds.
    **Average order value** = revenue ÷ orders (0 with no orders). **Units** = the sum of item quantities.
    **Discount** and **tax** = the sum of the order fields. Change % is rounded; growth from zero is 100.
    **New customers** (daily summary) = shoppers whose first order with the store was placed that day.
  - With `productId` or `category`, only the matching items count: revenue = their price × quantity, units = their
    quantities, orders = the orders containing them. `refunds`, `discount` and `tax` are then absent, since they
    belong to the whole order. The series takes refunds off the bucket they were issued in (net basis only).

Analytics tabs (ADR-027): `GET /overview`, `/sales`, `/orders`, `/location`. Each takes `from`, `to`, `compare`,
`granularity`, `basis` and `category` with the rules of `/summary` (`productId` and `userId` are not read), plus
`limit` (ranked lists, 1–50, default 10) and `format` (`json` default, or `csv`); a bad value is a 400 (`format: unknown
value`, `limit: must be between 1 and 50`). JSON is `{success, section:{from, to, compareFrom, compareTo, timezone,
granularity, …}}` (`compareFrom`/`compareTo` null with `compare=none`). Overview's headline figures and series come
from `/summary`'s daily table; everything else reads orders live. Cached per store, zone and query, cleared on order
changes, like the summary. `format=csv` returns the tab's main table as `text/csv` (UTF-8, CRLF, text cells
starting with `= + - @` prefixed with `'`), `Content-Disposition: attachment; filename="<tab>-<from>_<to>.csv"`, and is
audited as `ANALYTICS_EXPORTED` (`entityType` `report`, `entityId` the tab name), like `GET /export/{table}`.
- `GET /overview` → `basis, current, previous?, change?, series` as `/summary` (`change` = its `changePercent`;
  `previous`/`change` null without a comparison) + `byWeekday[7]{weekday, orders, revenue}` (1 = Monday; revenue before
  refunds), `byHour[24]` (orders per local hour) and `heat[7][24]` (orders per weekday row and hour). CSV: the series
  (`start, revenue, orders`).
- `GET /sales` (also takes the audience filter below) → `basis, series, previousSeries?, breakdown?{charged, discount,
  tax, shipping, refunds, net, couponOrders, couponOrderShare}, small, previousSmall`. `series` follows `basis` like the
  summary series; `previousSeries` is the comparison period's (null when off or `previousSmall`). `breakdown` covers
  whole orders placed in the range: `charged` = their totals, `refunds` = issued in the range, `net` = charged −
  refunds; null under a `category`. Revenue by category and payment method are on Products and Payments. CSV: `start,
  revenue, orders, previousRevenue`; with a segment the file is `sales-<gender>-<band>-<from>_<to>.csv`.
- `GET /orders` → `series, previousSeries?` (gross, revenue and orders per bucket), `byStatus` (lower-case status →
  count; `processing`, `shipped`, `delivered` always present), `fulfilment{placedToShipped, shippedToDelivered,
  placedToDelivered: {medianHours?, p90Hours?, count}, withoutHistory, deliveryTrend:[{start, medianHours?}]}`, `stuck:
  [{id, orderNumber, placedAt, ageDays, total}]`, `stuckCount`, `stuckAfterDays`, `size{averageItems, bands{1, 2-3, 4-5,
  6+}}`, `refunds?{orders, amount, rate}`, `truncated`. Timings use the first `Shipped` and `Delivered` entries of
  `statusHistory`; `withoutHistory` = shipped or delivered orders with neither, left out. Stuck = still `Processing` and
  placed more than the store's `commerce.stuckOrderDays` (default 3) days ago, at any date (not tied to the range),
  oldest first, at most `limit`. `refunds`: `orders` and `rate` (percent of orders placed in the range that have a
  refund not `failed`) count orders placed in the range, `amount` = refunds issued in the range; null under a
  `category`. Under a `category`, status, timings and size count the whole orders containing it. Figures cover at most
  the newest 50,000 orders of the range (`truncated: true` beyond). CSV: one row per order, newest first (`orderNumber,
  placedAt, status, items, total, discount, paymentMethod, hoursToShip, hoursToDeliver`), at most 10,000 rows, then a
  note row when cut.
- `GET /location?country=&state=&pinPrefix=` → `level` (`country`, then `state` once `country` is set, `pin_prefix`
  once `state` is set, `pin` once `pinPrefix` is set), `country` (label), `state`, `pinPrefix`, `rows:[{key, label,
  orders, revenue, averageOrderValue, share, change?, small}]`, `unrecognised?{orders, samples:[{raw, orders}]}`,
  `topProducts:[{productId, name, units, revenue}]`. By delivery address (`shippingInfo`). `state` is a code from
  `GET /reference/indian-states` and needs an Indian `country`; `pinPrefix` is 3 digits and needs `state`; otherwise
  400. Only India drills below country (another `country` value currently answers India's states: known problem P14
  in `docs/CHALLENGES_AND_LIMITATIONS.md`; the page only offers India). Countries are grouped case-insensitively (India's spellings as one), states normalised with `IndianStates` at
  read time (no migration), PINs by their first 3 digits (`invalid` / `unknown` when not 3 or 6 digits / missing).
  `share` = percent of the level's orders; `change` = percent change in orders against the comparison, null for
  `small` rows (fewer than 3 orders). `unrecognised` (state level only) = orders whose state is not on the list, with
  the 10 commonest raw values. `topProducts` = the 5 best sellers below country level (empty at country level). CSV:
  `level, key, label, orders, revenue, averageOrderValue, share`, never below `pin_prefix` (no 6-digit PIN in a file).

Sections (analytics step 3). Each takes `?from=&to=` with the same rules as `/summary` (no scope filters, no
comparison) and reads live data. Revenue here is the gross value of orders placed in the range: order `total`s, or
price × quantity for product figures. Shares are percentages with 1 decimal. Ranked lists hold the top 20 (places: 50).
- `GET /products` → `{success, products:{top:[{productId, name, units, revenue, orders}], categories:[{category, revenue, units, share}], stock:[{productId, name, variantId?, label?, stock, threshold, unitsSold, daysLeft?}], idle:[{productId, name, stock}], trending:{rising:[{productId, name, units, previousUnits, change?, isNew}], falling:[…]}, boughtTogether:[{productA, nameA, productB, nameB, orders}]}}`. `categories` looks the category up on the product (`uncategorised` when missing). `stock` = the low-stock lines (same rule as `GET /product/low-stock`); `daysLeft` = floor(stock × days in range ÷ units sold in range), 0 when out of stock, null when nothing sold. `idle` = products on sale (ACTIVE) created before the range ended with no sales in it. `trending` compares units with the previous period of the same length (ending the day before `from`): products with fewer than 3 units in both periods, and lines with no product id, are left out; ranked by the change in units (ties by name); `change` = percent change in units, absent when `isNew` (nothing sold before); falling includes products that stopped selling. `boughtTogether` = pairs of different products in at least 3 of the range's orders, most first, top 10 (`productA` sorts before `productB`); orders with more than 20 distinct products are skipped. Names in both: the latest order line's name, else the product's, else `Removed product`.
- `GET /customers` → `{success, customers:{customers, newCustomers, returningCustomers, repeatRate, top:[{userId, name?, email?, orders, revenue}], places:[{state?, city?, orders, revenue}], audience:{asOf, bands:[…], rows:[{gender, cells:[{buyers?, orders?, revenue?, share?, small}], total:{…}}]}}}`. Returning = ordered before the range; `repeatRate` = share of the range's buyers with 2+ orders in it; name and email from the buyer's latest order in the range (absent once erased); places by delivery address. `audience` = the range's signed-in buyers by gender (rows `female, male, unknown`, then `all` = column totals) and age band (`bands` = `18-24, 25-34, 35-44, 45-54, 55+, unknown`; `cells` follow them; `total` = the whole row). Age in whole years on `asOf` = the range's last day in the store's time zone, so a birthday inside the range can move a buyer up one band; no birth date, under 18 or a future birth date → `unknown`; no gender, an erased account or one that is gone → `unknown`. `share` = percent of the buyers' revenue in the range. Any cell or total with fewer than 5 distinct buyers (empty ones too) is `small: true` with `buyers, orders, revenue, share` null; so is any further cell or total that would let such a group be worked out from the totals (complementary suppression: no group of 1-4 buyers can be derived exactly from one table), which means a `small` item may hold 5 or more. The grand total is never hidden.
- Audience filter on `GET /sales`, `GET /products` and the Products tables of `GET /export/{table}`: optional `gender` (`female|male|unknown`) and `ageBand` (`18-24|25-34|35-44|45-54|55+|unknown`), case-insensitive; anything else → 400 `gender: unknown value` / `ageBand: unknown value`. Only orders by the range's signed-in buyers in that segment count (binned exactly as `audience` above, age on the range's last day; guests are in no segment). Read live, never from `daily_sales`. A segment is shown only when the matching item of the same range's `audience` table is shown (gender → its row total, band → its column total, both → that cell); otherwise the response has `small: true` and no figures: Sales `series: []`, no `breakdown` or `previousSeries`; Products every list empty, no `trending`; CSV header only. The Sales comparison uses the same segment with ages on the comparison period's last day and its own table; when that hides it, `previousSeries` is absent and `previousSmall: true`. Products `trending` does the same against the previous period (`previousSmall: true`, no `trending`). Narrowed Products never has `stock` (stock cover is the whole store's selling rate); `idle` = products this segment did not buy. CSV file names carry the segment (`sales-female-25-34-<from>_<to>.csv`, `top-products-male_<from>_<to>.csv`). Every response also has `small` and `previousSmall` (false without a segment).
- `GET /coupons` → `{success, coupons:{ordersWithCoupon, shareOfOrders, discount, codes:[{code, uses, discount, revenue}]}}` (codes upper-cased; `revenue` = totals of the orders that used it).
- `GET /payments` → `{success, payments:{granularity, methods:[{method, orders, amount, share}], refunds:[{start, count, amount}]}}` (`method` `unknown` when not recorded; `share` of orders; refunds bucketed as the summary series, failed ones left out).
- `GET /tax` → `{success, tax:{sellerState?, rows:[{month, rate, taxableValue, cgst, sgst, igst, tax}], totalTaxable, totalTax}}`. Per order and rate, tax = round(taxable × rate) to whole rupees as checkout charged it (lines saved without a rate count at 18%); buyer state (billing, else delivery) equal to the seller's state → half CGST, half SGST, otherwise IGST. Refunds are not deducted.
- `GET /export/{table}` → `text/csv` (UTF-8 with BOM, every row, text cells starting with `= + - @` prefixed with `'`), `Content-Disposition: attachment; filename="<table>_<from>_<to>.csv"`. Tables: `top-products, categories, stock, idle-products, trending, bought-together, top-customers, places, audience, coupons, payment-methods, refunds, tax`; unknown → 404. `audience` has one line per gender × band plus `all` totals (`gender, age_band, buyers, orders, revenue, share_percent`), hidden cells' numbers blank. Each download is audited as `ANALYTICS_EXPORTED` (`entityType` `report`, `entityId` the table).

### Ops
- `GET /actuator/health/liveness`, `/actuator/health/readiness`, `/actuator/prometheus`, `/actuator/info`
- `GET /api-docs` (springdoc OpenAPI JSON), `/swagger-ui.html`. Both are disabled in prod (`SPRINGDOC_ENABLED=false`).
- `GET /uploads/**`: static images, served with `X-Content-Type-Options: nosniff`.

### Product gallery and ratings (branch `feat/gallery-ratings`, 2026-12-10)

**Images (storage module).** `FileStorage.storeImage` keeps validating by magic number (max 5 MB), then for
JPEG and PNG (and GIF, first frame) decodes with ImageIO, downscales so the longest side is at most 1600 px,
and writes three files with the same random stem:
`uploads/<tenant>/<y>/<m>/<d>/<uuid>-1600.jpg`, `<uuid>-960.jpg`, `<uuid>-480.jpg` (JPEG quality 0.82; PNG with
transparency keeps PNG: `-1600.png` etc.). The returned path is always the `-1600` one. Images smaller than a
size are not upscaled (that size is still written, at the source size). WEBP (no ImageIO codec) and anything
ImageIO cannot decode is stored as uploaded with its old name and no siblings. `delete(path)` also deletes the
`-960`/`-480` siblings of a `-1600` path. Quota counts all three files.

**Gallery size.** A product holds up to 10 gallery images (`details.images`, was 5): multipart `images` max 10.

**Rendering contract (frontend).** A path matching `/-1600\.(jpg|png)$/` has siblings: build
`srcset="<…-480> 480w, <…-960> 960w, <…-1600> 1600w"` with a `sizes` per slot; any other path is used as is.

**Ratings.** One rating (integer 1–5) per signed-in user per product, changeable; only **verified buyers**
(the user has a paid order, not cancelled or refunded, that contains the product) may rate.
- Collection `product_ratings`: `{_id, tenantId, productId, userId, stars, createdAt, updatedAt}`, unique index
  `(tenantId, productId, userId)`.
- Counters on the product document: `ratingCount` (int), `ratingSum` (long), `ratingStars` (int[5], count per
  star 1..5). Average = `ratingSum / ratingCount`, rounded to 1 decimal in the API; 0 ratings → average `0`.
- A rating write is one atomic upsert on `product_ratings` (findAndModify, returns the previous doc), then one
  atomic `$inc` on the product: new rating → `count+1, sum+stars, stars[s]+1`; changed rating →
  `sum+(new-old), stars[old]-1, stars[new]+1`; same stars → no product update. No read-modify-write of the
  counters, so concurrent raters never lose an update. A crash between the two writes can leave counters off by
  one rating: `RatingService.recount(productId)` rebuilds them from `product_ratings` (used by the demo seeder
  and tests; no endpoint yet).
- Audited as `PRODUCT_RATED` (entityType `product`, entityId the product id, before/after stars) via the audit
  module, actor the user.

`POST /product/{id}/rating` (signed in) body `{stars}` → 200 `{success, rating:{average, count, stars:[c1..c5]},
myRating}`; 400 `stars: must be 1 to 5`; 401 signed out; 403 `Only customers who bought this product can rate
it`; 404 unknown or non-public product. Rate-limited like other writes.

Every `ProductView` (list, latest, search, details) gains `rating: {average, count}` (counts per star only on the
details response as `rating.stars`). `GET /product/{id}` adds `myRating` (int or null) and `canRate` (bool) when
the caller is signed in, so the product page needs no extra call.

**Demo data (local only, `DEMO_CATALOG=true`).** Each demo product uses real CC0 photos bundled in
`backend/src/main/resources/demo/photos/<product-slug>/1..n.jpg` (5–6 per product, 1200 px, sources in `CREDITS.txt`
there): photo 1 is the main photo, the rest the gallery, all stored through `storeImage` (compressed with siblings)
and tagged `demo-photos`. On startup, demo products (brand `6Pack Demo`) without that tag get the bundled photos once,
so an existing local store is upgraded; a demo product with no bundled photos and fewer than 5 pictures gets a
generated 5–10 image gallery instead. Demo ratings: 3–40 ratings per demo
product from synthetic user ids `demo-rater-<n>` written through the same counter path (not the buyer check).

### Product page sections (branch `feat/product-page-sections`, 2026-12-10)

The product page shows tabs **Description | Specifications | Reviews (n)** under the buy box, then **Similar
products**. Build order: must (tabs, description, derived specs, ratings in the Reviews tab), easy (similar
products), hard (admin-edited specifications, written reviews).

**Similar products (no new endpoint).** The page calls the existing `GET /product/all?category=<product.category>&page=1`
once, when the section scrolls into view, drops the current product and shows at most 8 cards. Call budget:
details on load (1) + similar on scroll (1).

**Specifications.** `details.specifications`: ordered list `[{name, value}]`, max 30 entries, `name` 1–60 chars,
`value` 1–300 chars, trimmed, blank entries dropped, duplicate names (case-insensitive) rejected with 400.
- Sent by the admin product form as the multipart field `specifications` (JSON string of the list); absent field
  keeps the stored list, `[]` clears it. Returned on every product view as `specifications` (`[]` when none).
- Audited with the product update diff like other details fields. Demo catalog seeds 4–8 per product.
- The storefront Specifications tab shows brand, SKU (chosen variant), category, country of origin and the
  option axes first, then `specifications` in order.

**Written reviews.** A review is the rating plus optional text; same eligibility (verified buyers), same record.
- `POST /product/{id}/rating` body `{stars, title?, body?}`: `title` ≤ 100 chars, `body` ≤ 2000 chars, trimmed,
  blank → null; sending only `stars` keeps any stored text. Plain text only (rendered escaped, newlines kept).
  `product_ratings` gains `title`, `body`. The `PRODUCT_RATED` audit diff keeps `stars` and adds
  `textChanged: true|false`; the review text itself is not copied into the audit log.
- `GET /product/{id}/reviews?page=1` (public; optional auth): newest `updatedAt` first, only ratings with a
  title or body, 10 per page →
  `{success, reviews: [{id, stars, title, body, author, verified: true, createdAt, updatedAt}], page, totalPages, total, mine}`.
  `author` is the reviewer's first name plus last initial ("Asha K."), or "Customer" when unknown or erased.
  `mine` is the signed-in user's own `{stars, title, body}` or null. `Cache-Control: no-store` when signed in.

## Error handling conventions
Every error is `{"success": false, "message": "<human readable>"}` with the right status:
400 validation or a bad id, 401 not authenticated or a bad token, 403 not an admin or not the owner, or a store
limit reached ("This store has reached its limit of N products", "This store has used its upload storage"),
404 not found, 409 conflict (duplicate email or coupon, out of stock), 413 upload too large,
429 rate limited (login limiter per IP, or the store's requests per minute, with `Retry-After`), 502 payment provider failure, 500 unexpected. A 500 never leaks a stack trace or internal
detail; it's logged with the traceId. Validation messages name the field.
