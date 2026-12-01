# Development and deployment

## Local development

Use JDK 17 or newer and Node.js 22+. Install frontend dependencies with `npm ci` in `frontend/`. The Maven Wrapper downloads Maven and uncached Java dependencies on its first run.

`npm run dev` in `frontend/` starts both services. `scripts/run-spring-backend.sh` loads `backend/.env`, falling back to a root `.env`. It selects PostgreSQL when all required connection values are present and the local H2 profile otherwise. The web application waits for the API before starting Vite.

To run the services separately, start the API from the repository root:

```bash
sh scripts/run-spring-backend.sh
```

Then start the UI in another terminal:

```bash
cd frontend
npm run frontend
```

The API listens on port 8080 and Vite on port 3000. `CALOJOY_API_URL` can override the Vite proxy target.

## Local data and API reference

The `local` Spring profile uses a file-backed H2 database at `backend/data/calojoy` and recreates the schema and reference data on startup. To retain an initialized local database, run from `backend/` with both profiles:

```bash
./mvnw spring-boot:run -Dspring-boot.run.profiles=local,persist
```

The local H2 console is at [localhost:8080/h2-console](http://localhost:8080/h2-console). Use `jdbc:h2:file:./data/calojoy;MODE=PostgreSQL;AUTO_SERVER=TRUE`, username `sa`, and an empty password.

To include the generated API reference, enable the Maven `dev` profile:

```bash
./mvnw spring-boot:run -Dspring-boot.run.profiles=local -Pdev
```

The reference is available at [localhost:8080/swagger-ui.html](http://localhost:8080/swagger-ui.html).

## API surface

Paths below are backend paths. Browser requests prepend `/api`.

| Base path | Responsibility |
| --- | --- |
| `/user` | Registration, current user, search, profile, targets, and avatar |
| `/log` | Food and activity history, creation, editing, and soft deletion |
| `/food` | AI estimation from a photo or item list; public health check |
| `/xp` | XP history, level, and latest transaction |
| `/streak-challenge` | Challenge acceptance, current status, and history |
| `/competition` | Current weekly group and leaderboard |
| `/friendships` | Friend requests, responses, and activity feed |
| `/invitations` | Invitations, responses, completion, and photos |
| `/quests` | Open quests and reward claims |
| `/references` | Food, activity, and location catalogues |
| `/csrf` | CSRF token cookie |
| `/admin` | Admin-only statistics, regrouping, and quest creation |

Spring Security handles `POST /login` and `POST /logout`. The frontend admin entry point is `/admin`.

## Configuration

Copy `backend/.env.example` to `backend/.env` for local configuration. Keep credentials out of version control.

| Variable | Purpose |
| --- | --- |
| `GEMINI_API_KEY` | Enables AI photo and item-list estimates |
| `GEMINI_MODEL` | Overrides the configured Gemini model |
| `PG_HOST`, `PG_PORT`, `PG_DATABASE`, `PG_USER`, `PG_PASSWORD` | PostgreSQL connection |
| `PG_SSLMODE` | PostgreSQL TLS mode; defaults to `require` |
| `ADMIN_PASSWORD` | Admin account password; set a deployment-specific value before exposing the service |
| `APP_CORS_ALLOWED_ORIGIN` | Frontend origin when calling the API across origins |
| `SESSION_COOKIE_SECURE` | Set to `true` for HTTPS deployments |
| `SESSION_COOKIE_SAME_SITE` | Defaults to `lax` |
| `APP_SESSION_JDBC_ENABLED` | Enables database-backed sessions |
| `APP_MAINTENANCE_SCHEDULING_ENABLED` | Enables maintenance scheduling inside the web process |
| `APP_DEMO_SEED` | `off` by default; `seed` creates missing demo data, `refresh` rebuilds demo accounts and their history |

Optional backend demo accounts use `<key>@demo.calojoy.test` and password `123456`; persona keys are defined in `DemoPersonas.java`. Seed only a disposable demonstration database. `refresh` deletes and rebuilds those demo accounts.

## Deployment

The root `Dockerfile` builds the backend and runs it with the `Australia/Sydney` timezone. `GET /food/health` is the health check. PostgreSQL credentials and the AI key are supplied by the hosting environment.

The hosted backend runs on Azure Container Apps (Consumption plan, scales to zero) with Neon Postgres. `scripts/deploy-azure.sh` builds the image, pushes it to GitHub Container Registry, and creates or updates the web app and both maintenance jobs. It reads settings from `backend/.env.azure`; copy `backend/.env.azure.example` to start. Re-run the script to redeploy.

Build the frontend with `npm run build` from `frontend/` and serve `frontend/dist/`. On Netlify, `frontend/public/_redirects` proxies `/api/*` to the backend and falls back to `index.html` for client routes. Update the proxy target when deploying another backend. Leave `VITE_API_BASE_URL` unset to use this same-origin proxy.

The web service sets `APP_SESSION_JDBC_ENABLED=true` so logins survive scale-to-zero, and `APP_MAINTENANCE_SCHEDULING_ENABLED=false` because the maintenance jobs run separately:

| Worker argument | Sydney schedule | UTC cron |
| --- | --- | --- |
| `--maintenance-job=daily-cleanup` | Daily at 03:00 | `0 16,17 * * *` |
| `--maintenance-job=weekly-groups` | Monday at 00:00 | `0 13,14 * * SUN` |

Each worker uses the backend image, checks Sydney local time, and exits in the unused UTC slot to account for daylight saving time.

A new production database needs its reference data once. Start the backend against it so Hibernate creates the tables, then load `LOCATION.sql`, `FOOD_REFERENCE.sql` and `ACTIVITY_REFERENCE.sql` from `backend/src/main/resources/sql/` and advance the `food_reference_food_id_seq` and `activity_reference_activity_id_seq` sequences to the highest ids. To add demo accounts, run once with `APP_DEMO_SEED=seed`. Seeding sends many small statements, so over a long network path it is much faster to seed a local Postgres and copy it across with `pg_dump`.
