# feed-service

The swapr service that scores items for each user's recommendation feed. It has no database. It started as a copy of `user-service`, so its build, lint, configuration, authentication and delivery pipeline match that reference service.

Stack: Java 25, Spring Boot 4, Maven, Checkstyle (Google rules, 120 columns), deployed to Render as a GraalVM native image.

## Running locally

Prerequisites: JDK 25. Docker is not needed.

Once, copy `.env.example` to `.env` and fill in the QA Supabase project URL and a local internal token. The token must match the one of the user-service and listing-service that the two URLs point at. `.env` is gitignored.

```sh
./mvnw spring-boot:run
```

With no profile set, the `local` profile is active. It reads `.env` from the repo root. Local auth points at the QA Supabase project, so sign in through the QA project to get a JWT. The service listens on port 8085. Real environment variables override the values in `.env`.

Run the linter and unit tests with:

```sh
./mvnw verify
```

The unit tests need no Docker, network or database.

## Environment variables

| Variable | Purpose | Default |
|---|---|---|
| `SPRING_PROFILES_ACTIVE` | `local`, `qa` or `prod`. Render sets it per service. | `local` |
| `PORT` | HTTP port. Render sets it. Local runs listen on 8085. | `8085` |
| `SUPABASE_URL` | Supabase project URL, for example `https://<ref>.supabase.co`. The JWT issuer and JWKS address are built from it. | none (`.env` locally) |
| `INTERNAL_TOKEN` | Shared service-to-service secret for `/internal/**`, also sent on calls to user-service and listing-service. Secret. Startup fails when it is empty. | none (`.env` locally) |
| `USER_SERVICE_URL` | Base URL of user-service, for profiles, dismissals and the category tree. The feed answers 503 when it is empty or unreachable. | none (`.env` locally) |
| `LISTING_SERVICE_URL` | Base URL of listing-service, for the listings to rank. The feed answers 503 when it is empty or unreachable. | none (`.env` locally) |
| `CORS_ALLOWED_ORIGINS` | Comma-separated origins allowed to call `/v1/**` from a browser. | none (`.env` locally) |

YAML holds defaults only and reads every per-environment value from an environment variable, including for local runs. Locally those come from `.env`; in QA and prod they are set in Render. Secrets are never committed.

## Feed

`GET /v1/feed?cursor=&limit=` returns the available listings within the signed-in user's radius of their city, best match first, without their own listings and those they dismissed:

```json
{ "items": [{ "listingId": "<uuid>", "distanceKm": 3 }], "nextCursor": null }
```

- `distanceKm` is rounded to whole kilometres, at least 1. Display data comes from listing-service's `GET /v1/listings/{id}`.
- `limit` is 1 to 50, default 20. Pass `nextCursor` back as `cursor` for the next page; it is null on the last page.
- The score is `(0.4 x interest + 0.25 x proximity) / 0.65`. Interest is the best of `weight x 0.5^steps` over the user's interests, where `steps` counts the parent-child links between the two categories, and 0 across different roots. Proximity is `1 - distance / radius`, never below 0. Equal scores are ordered by listing ID.
- 400 lists every invalid field. 409 says whether the location, the interests or both are missing. 503 means a call to another service failed or took longer than 5 s to connect or 10 s to read.

## Endpoints and security

- `/actuator/health` reports overall health. It has no `db` component, and is `UP` once the app has started. Details are never shown.
- `/actuator/health/liveness` is the liveness probe. Render's health check uses it, as for every other service.
- `/v3/api-docs` serves the OpenAPI document without auth.
- `/v1/**` needs a Supabase JWT: issuer `<SUPABASE_URL>/auth/v1`, audience `authenticated`, signed by a key from the project's JWKS. The `sub` claim is the user's UUID and the principal name.
- `/internal/**` needs the `X-Internal-Token` header. A missing or wrong token gets 401. A request with the right token that also carries an `Authorization` header gets 403, so user JWTs never reach internal endpoints.
- Every other path is denied. Authentication and access errors are RFC 9457 Problem Details.

## Pipeline

`.github/workflows/pipeline.yml` has five jobs:

1. `verify` runs `./mvnw verify` (Checkstyle and unit tests) on every push to any branch and on pull requests. Any Checkstyle warning or failing test fails the run.
2. `image` runs on pushes to `main` only. It builds the native image from the `Dockerfile` and pushes `ghcr.io/<org>/feed-service:<commit-sha>`. There is no `latest` tag.
3. `deploy-qa` deploys that exact image to QA through the Render deploy hook in the GitHub Environment `qa`, and waits until the deploy is live.
4. `e2e` runs the whole integration test suite against QA by calling `integration-test-suite`'s reusable workflow. A failing suite skips `deploy-prod`, so no prod approval is offered.
5. `deploy-prod` waits for approval on the GitHub Environment `prod`, then deploys the same image to prod and waits until it is live. It never rebuilds, so prod runs only what passed in QA.

Both deploy jobs run `.github/scripts/render-deploy.sh`. It triggers the deploy hook, reads the deploy ID from the response, then polls the Render API every 15 seconds until the deploy is `live`. A failed, cancelled or replaced deploy, an error response, or no live deploy 15 minutes after the trigger fails the job with an `::error::` annotation naming the environment, the deploy ID and the last status. Render 5xx responses are retried until the limit.

The workflow has one concurrency group per branch, so runs on `main` go one at a time from QA deploy through prod deploy, and a later merge can never replace the QA build while an earlier one is being tested. A run waiting for prod approval holds the group, so approve or reject it to let the next merge deploy. Only the newest queued run is kept. After a deploy, check `/actuator/health` by hand and confirm the status is `UP`.

Build the native image locally with `docker build -t feed-service .`, or without Docker using `./mvnw -Pnative native:compile` on a GraalVM JDK 25.
