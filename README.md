# Calojoy

**Food and activity tracking with AI meal estimates, personalized nutrition targets, and social challenges.**

Calojoy turns daily health logs into visible progress. Users can estimate a meal from a photo, record a workout with a timer, and earn XP toward levels and avatar customization. Streak challenges, friends, and weekly leaderboards support a consistent logging habit across mobile and desktop.

[Hosted application](https://calojoy.at.chingyu.site) · [Local walkthrough](#try-it-locally)

Hosting check on 2026-11-30: the frontend loads, but the proxied API health endpoint returns a Railway 404. Full hosted functionality is pending backend connectivity restoration; the local walkthrough remains available.

<p>
  <img src="docs/images/dashboard.jpg" alt="Calojoy daily dashboard with nutrition targets, XP, and streak progress" width="260" />
  <img src="docs/images/activity-review.jpg" alt="Activity review showing duration, estimated calories burned, and XP after the daily cap" width="260" />
</p>

## Product

| Area | Capabilities |
| --- | --- |
| Nutrition | Photo and text meal estimates with Gemini; reference-food search; calorie and macro tracking; editable meal history |
| Activity | 35 activity types, manual logging, live timers, and activity history |
| Personalization | Profile-based nutrition targets, target history, and avatar customization |
| Progress | XP ledger, daily earning caps, levels, and opt-in 10/25/50-day streak challenges |
| Community | Friend requests, activity feed, invitations with photos, and weekly group rankings |
| Administration | Usage statistics, competition regrouping, and targeted quests |

## Engineering highlights

- **Consistent XP accounting.** Food and activity changes recalculate ledger entries, including daily caps and edits that move a log between dates. Challenge bonuses count toward lifetime XP and are excluded from weekly rankings.
- **Session authentication across deployments.** The frontend calls a same-origin `/api` proxy, keeping session cookies first-party. Spring Security checks CSRF tokens on session-authenticated changes; JDBC sessions support backend restarts.
- **Server-owned business rules.** Validation, authenticated ownership, soft deletion, and transaction handling live in the Spring services. The UI provides review steps and explains expired edit windows.
- **Independent maintenance workers.** Daily cleanup and weekly grouping can run as separate scheduled jobs, allowing the web service to scale to zero.
- **Automated verification.** Backend unit, repository, API, and workflow tests run against isolated H2 databases. Maven `verify` enforces at least 85% overall branch coverage; frontend tests cover scoring, nutrition boundaries, and avatar rewards.

## Architecture

```mermaid
flowchart LR
    UI[React + TypeScript] --> Proxy[Same-origin /api proxy]
    Proxy --> API[Spring Boot + Spring Security]
    API --> Services[Domain services + XP ledger]
    Services --> DB[(PostgreSQL)]
    Services --> Gemini[Gemini meal estimation]
    Jobs[Scheduled maintenance workers] --> Services
```

| Layer | Technologies |
| --- | --- |
| Frontend | React 18, TypeScript, Vite, React Router |
| Backend | Java, Spring Boot 4, Spring Security, Spring Data JPA, Bean Validation |
| Data | PostgreSQL; H2 for local development and tests |
| AI | Gemini for image recognition and nutrition estimates |
| Deployment | Docker, Azure Container Apps (web service and scheduled jobs), Neon, Netlify frontend |
| Verification | JUnit, Mockito, Spring Boot Test, JaCoCo, Node test runner, TypeScript |

The local Vite proxy and production Netlify proxy strip `/api` before forwarding requests to Spring Boot. The browser obtains an `XSRF-TOKEN` cookie from `GET /csrf` and sends it as `X-XSRF-TOKEN` with changes. See the [authentication decision record](docs/adr/0001-spa-auth-no-basic-popup.md).

## Try it locally

Prerequisites: JDK 17 or newer, Node.js 22+, and npm. The repository includes a Maven Wrapper.

```bash
cd frontend
npm ci
npm run dev
```

Open [localhost:3000](http://localhost:3000). This command starts the API on port 8080 and the frontend on port 3000. Without PostgreSQL credentials, the API uses the local H2 profile, which resets its data at startup. Register an account to explore the full application.

For photo and text meal estimation, copy `backend/.env.example` to `backend/.env` and set `GEMINI_API_KEY` before starting. These endpoints return 503 when no key is configured. AI estimates can be reviewed and edited before saving.

For a quick UI walkthrough with browser-local demo data:

```bash
cd frontend
npm ci
npm run frontend:mock
```

Sign in with any email and a password of at least six characters. This mode stores data in the browser and does not call the API. It is enabled only by the explicit mock mode.

## Verification

Local verification on 2026-11-30: **573 backend tests passed**, **94.88% branch coverage**, **19 frontend tests passed**, and a successful production frontend build.

Run each block from the repository root:

```bash
cd frontend
npm test
npm run build
```

```bash
cd backend
./mvnw clean verify
```

Maven writes test results to `backend/target/surefire-reports/` and the coverage report to `backend/target/site/jacoco/index.html`. See the [backend test guide](backend/tests/README.md) for isolation details and targeted runs.

## Technical documentation

- [Development and deployment](docs/development.md): configuration, persistent local data, API reference, and maintenance jobs.
- [Domain rules](docs/business_logic/_overview.md): nutrition, XP, streaks, friendships, competitions, and administration.
- [Data model](docs/db/Tables_with_def.md): entities, relationships, and reference data.
- [UI behavior](docs/ui/business-logic-ux.md): screen responsibilities, validation, and server integration.

## Contributors

Calojoy is a team project. Original contributors: Noel Khan, Winston Wijaya, Jeannie Chang, Kelvin Yang, and Harish Lokhanta.

This repository starts from the team's final version, so the original commit history is not included. In that history, Jeannie Chang (who maintains this repository) wrote 188 of the 279 commits:

- **Frontend:** Home, the food capture, review and edit flow, and Notifications, matched to the Figma designs; the API service layer behind them.
- **Backend:** the JPA data model and unified user and profile persistence; XP, nutrition and duplicate-log rules; `GET /xp`; weekly group generation; Gemini food recognition.
- **Deployment:** the Railway and Netlify setup, database-backed sessions and cron maintenance jobs for serverless hosting, and seeded demo users.
- **Documentation:** the business-logic rules and flowcharts, and the final presentation.
