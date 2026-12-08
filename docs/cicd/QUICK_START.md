# Quick start

The shortest paths to run, test and ship. Details are in the linked pages.

## Run everything locally

```bash
secrun projects/6pack/root -- docker compose up --build
```

- App: http://localhost:8081 · API: http://localhost:8080 (change with `FRONTEND_PORT` / `BACKEND_PORT`)
- Dev credentials are stored in the central `pass` entry `projects/6pack/root`; `secrun` supplies them to Compose without a local `.env` file.
- The store admin signs in with `ADMIN_EMAIL` / `ADMIN_PASSWORD`. The optional platform admin uses `PLATFORM_ADMIN_EMAIL` / `PLATFORM_ADMIN_PASSWORD`; set both values in the entry to create that account. Bootstrap passwords must be at least 12 characters, and accounts are created only when missing.
- If `pass` / `secrun` is unavailable, copy `.env.example` to `.env`, set `JWT_SECRET` and `ADMIN_PASSWORD` (at least 12 characters), then run `docker compose up --build`.
- The first store admin visit asks you to accept the policies and the admin agreement.
- An empty local store gets a demo catalog (12 products in 3 categories) at startup; `DEMO_CATALOG=false` starts empty. It is set only in `docker-compose.yml`, never in k8s.
- Payments use the **fake** gateway, so checkout works with no keys. Password-reset and email-verification links
  are written to the backend log (`MAIL_LOG_LINKS=true`).
- Metrics and traces: `TRACING_EXPORT_ENABLED=true docker compose --profile observability up --build`

For day-to-day development run only MongoDB in Docker and the apps on the host (see the root [`Readme.md`](../../Readme.md)).

## Test

```bash
cd backend && mvn verify                                   # unit + integration (Docker needed) + module boundaries
cd ecommerce-frontend && npm run lint && npm run build
```

## Ship

1. Push a branch. CI runs the checks, builds and scans the images, and deploys to `test-env`.
2. Open a PR to `main`. It runs the checks only.
3. Merge to `main`. CI deploys to `prod-env` and rolls back by itself if the rollout is not ready.

First time on a new cluster or repository? Work through the [deployment checklist](DEPLOYMENT_CHECKLIST.md).

## Where things are

- Pipeline: [`.github/workflows/main.yml`](../../.github/workflows/main.yml) — explained in [README.md](README.md)
- Cluster manifests and sealed secrets: [`k8s/`](../../k8s/README.md)
- Payments: [`../RAZORPAY_INTEGRATION.md`](../RAZORPAY_INTEGRATION.md) · API docs: [`../SWAGGER_API_DOCS.md`](../SWAGGER_API_DOCS.md)
