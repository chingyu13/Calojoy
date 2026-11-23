# Calojoy — ELEC5619 Practical 04 Group 5

Calojoy is a responsive web app that makes food and exercise tracking cheap and rewarding enough to become a
daily habit. Meals can be logged from a photo (AI estimation), workouts by form or timer, and every log is
measured against personal calorie and macronutrient targets and earns XP. Levels unlock avatar looks, and
streak challenges, friends, invitations and a weekly group leaderboard give people a reason to come back.

Final report: [`docs/final_doc/ELEC5619_CaloJoy_Final_Report.pdf`](docs/final_doc/ELEC5619_CaloJoy_Final_Report.pdf).
Presentation slides: [`docs/final_doc/index.html`](docs/final_doc/index.html).

## Features

| Area | What users can do |
| --- | --- |
| Account and profile | Register, sign in, edit health metrics; daily calorie and macro targets are calculated from the profile, with history |
| Food | Search reference foods, estimate a meal from a photo or item list with Gemini, log, edit and soft-delete meals |
| Activity | 35 activity types with their own units, manual entry or live timer, edit and soft-delete |
| Progression | XP ledger with daily caps, a level every 250 XP, avatar unlocks, opt-in 10/25/50-day streak challenges, quests |
| Social | Friend requests and feed, invitations to exercise or eat together (with photo), weekly groups and leaderboard (reset every Monday, Sydney time) |

## Tech stack

- **Frontend:** React, TypeScript, Vite, React Router (`frontend/`)
- **Backend:** Spring Boot 4, Spring MVC, Spring Security (session login, CSRF), Bean Validation, Spring Data JPA / Hibernate (`backend/`)
- **Database:** PostgreSQL in production, H2 for local runs and tests
- **AI:** Gemini (photo recognition and calorie estimation)
- **Deployment:** Railway (backend, `railway.toml`, `Dockerfile`) and Netlify (frontend, `/api` proxy in `frontend/public/_redirects`)

## How the parts talk

The browser only calls `/api/*`. Vite (locally) or Netlify (production) proxies it to Spring Boot and strips
the `/api` prefix, so the session cookie stays first-party. Every change sends the `X-XSRF-TOKEN` header,
taken from the cookie issued by `GET /csrf`.

| Controller | Base path | Purpose |
| --- | --- | --- |
| UserController | `/user` | Register, current user, user search, profile, nutrition-target history, avatar |
| LogController | `/log` | Food and activity logs (create, read, edit, soft-delete) |
| FoodController | `/food` | AI estimation from a photo or an item list |
| XpController | `/xp` | XP history, level, latest transaction |
| StreakChallengeController | `/streak-challenge` | Accept, view and history of streak challenges |
| CompetitionController | `/competition` | This week's group and leaderboard |
| FriendshipController | `/friendships` | Friends, requests, replies, friend feed |
| InvitationController | `/invitations` | Invite a friend, reply, complete, photo |
| QuestController | `/quests` | Open quests and claiming them |
| ReferenceController | `/references` | Food, activity and location catalogues |
| CsrfController | `/csrf` | Issues the CSRF token cookie |
| AdminController | `/admin` | Admin statistics, regroup, quests (admin only) |

Login (`POST /login`) and logout (`POST /logout`) are handled by Spring Security. With the `dev` profile the
full API documentation is at `/swagger-ui.html`. Business rules are documented in
[`docs/business_logic/`](docs/business_logic/_overview.md).

The Railway web service enables Serverless and sets `APP_SESSION_JDBC_ENABLED=true` to store logins in PostgreSQL.
It sets `APP_MAINTENANCE_SCHEDULING_ENABLED=false` once both Railway Cron services are deployed.
Daily cleanup runs at 03:00 Sydney time (`0 16,17 * * *` in UTC) and weekly grouping runs on Mondays at 00:00
Sydney time (`0 13,14 * * SUN` in UTC). Each worker uses the backend image, selects its job with
`--maintenance-job=daily-cleanup` or `--maintenance-job=weekly-groups`, and exits immediately in the unused UTC slot.

### Run locally


```bash
# 1. Spring Boot API on :8080 (includes food AI)
# Local instance starts a H2 "in-memory" DB
# dev profile is needed to autogenerate API documentation
cd backend && ./mvnw spring-boot:run -Dspring-boot.run.profiles=local -Pdev  

# 2. Vite on :3000 (or both via concurrently)
cd frontend && npm install && npm run dev
```

Copy `backend/.env.example` to `backend/.env` and fill in `GEMINI_API_KEY` before
starting. Spring uses it for `/food/calories` and `/food/vision`. Those two endpoints return 503 when the key is missing. Open <http://localhost:3000>. To verify a production build, run
`npm run build` in `frontend/`.

**Frontend only (no backend):** `cd frontend && npm run frontend:mock` serves the UI on :3000 with every
API call answered in the browser by `src/services/mockBackend.ts`. Sign in with any email and a 6+
character password (the account is created on first use); data stays in that browser's localStorage.
Normal builds never include the mock.

#### Backend Debugging
To quick test (using HTTP Basic Auth) the backend run,
```sh
curl -i -X PUT http://localhost:8080/user/profile \
  -u alice@alice.com:helloworld \
  -H "Content-Type: application/json" \
  -d '{
    "name": "Alice",
    "username": "alice",
    "mobile": "0400000000",
    "bioGender": "FEMALE",
    "dateOfBirth": "2000-01-01",
    "heightCm": 165.0,
    "weightKg": 60.0,
    "cityId": 1
  }'
```

By default a user with the username "Alice" and password "helloworld" is initialized on the database. The command above will initialize Alice with a default profile.

Note that on subsequent changes, the database will be cleared by default. To persist the database, first run the command above setting `profiles=local`. Then set the profile flag to equal `-Dspring-boot.run.profiles=local,persist`. This config will persist the database across changes.

When running the Spring Web server, 2 further endpoints are exposed. First, is http://localhost:8080/h2-console. This provides a web console to interact with the H2 in-memory database instance. The JDBC URL is the path to the `calojoy` database located in `backend/data/calojoy`. For example, the JDBC URL would be

```
jdbc:h2:<path-to-repo>/backend/data/calojoy
```

Leave everything else as default.

![H2 Console](.github/images/h2-console.png)


Finally, to view the API documentation visit, http://localhost:8080/swagger-ui.html.

![Swagger API Docs](.github/images/swagger.png)

## Tests

```bash
cd backend && ./mvnw clean verify   # 567 tests; JaCoCo fails the build below 85% branch coverage
cd frontend && npm test             # business-rule tests for the frontend
```

See [`backend/tests/README.md`](backend/tests/README.md) for the test layout.

## Frontend routes

| Route | Page |
| --- | --- |
| `/login`, `/register` | Sign in and registration |
| `/plan` | Initial plan after onboarding |
| `/home` | Daily dashboard |
| `/food`, `/food/capture`, `/food/review`, `/food/edit`, `/food/logged`, `/food/history` | Food logging flow and history |
| `/activity`, `/activity/timer`, `/activity/review`, `/activity/afterwards`, `/activity/history` | Activity logging flow and history |
| `/xp` | XP and level |
| `/ranking` | Weekly leaderboard |
| `/notifications` | Invitations and alerts |
| `/profile`, `/profile/edit`, `/profile/friends` | Profile, avatar and friends |

## Team

| Member | Student ID | Role |
| :--- | :--- | :--- |
| Noel Khan | 550868905 | Product Owner, Full Stack Developer, CI/CD Lead |
| Winston Wijaya | 520372663 | Full Stack Developer, Backend Lead |
| Jeannie Chang | 540791765 | UI/UX, Data Lead and Integration Lead |
| Kelvin Yang | 550303705 | Testing Lead, Frontend Developer |
| Harish Lokhanta | 530380285 | Frontend Lead, Backend Developer |
