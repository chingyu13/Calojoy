# Calojoy UI and business-rule alignment

The React frontend presents the domain rules documented in `docs/business_logic` and the data model in `docs/db/Tables_with_def.md`. Account data, logs, XP, challenges, and community features are persisted through the Spring API.

## Screen map

| Area | Screens and actions | Rules represented |
|---|---|---|
| Today | Nutrition balance, log food/activity, recent entries, weekly burn, streak-challenge offer popup, challenge complete / streak ended popup (once per challenge), ongoing streak pill in the Daily Fitness card | Four nutrition bands; 11 nutrition XP/day; ledger totals; 250 XP/level |
| Food | Date-filtered history, reference-food selector, custom nutrition, photo import, review, save, edit, delete | Multiple items per log, portion grams and all macros, explicit nutrition source, 48-hour event window, labels derived from time |
| Activity | Date-filtered history, all 35 reference activities, dynamic details, optional calorie burn, existing count-up/countdown timer, review, edit, delete | Reference rates and point caps; decimal XP; 60 XP/day; duplicate checks |
| Notifications (Alerts tab) | Open admin quests with a Claim button, streak-challenge offer (10/25/50 days) or ongoing challenge, incoming friend invites with Accept/Decline, and a 7-day feed: XP earned, challenge started/completed/ended, friends' activities. New items get a dot; the tab badge counts unread items plus pending offer and invites | One ongoing challenge; challenge rewards; only the receiver responds to a request; only accepted friends' activities are shared |
| Ranking | Two views: Weekly ranking and My XP (level, challenge progress and history, link to XP history). Opens on Weekly ranking when the user is in this week's group, otherwise on My XP | Tied competition ranks, weekly reward exclusions, 250 XP/level |
| Profile | Onboarding, edit, calculated-target preview, target history, Friends card (avatar row) opening the Friends page: Friends / Requested / Invited tabs plus Add friends search | Required name, biological sex, birthday, height, weight, goal and city; optional mobile; nutrition-input changes create snapshots |

The desktop layout uses a persistent sidebar and working dashboard. Mobile uses six bottom navigation destinations (Home, Food, Activity, Ranking, Alerts, Profile). Forms have visible labels, inline validation, clear review/confirmation actions, keyboard focus indicators and a native delete dialog that traps focus and returns focus on dismissal. History shows closed edit windows rather than offering actions that will fail. No manual daily XP goal, joy/fitness score, automatic always-on streak, unsupported social sign-in, or nonfunctional integration button remains in the visible flows.

## XP and editing

- Food XP is a single mutable `NUTRITION_BONUS` transaction per event date, including zero, matching the documented rule. Food changes update that row; food items do not earn independent rewards.
- Activity XP uses `min(value × rate, configured cap)` for each configured detail and a combined daily cap of 60. Activities on a date get the daily allowance in event-time order (earliest first), as the backend's `XpService` does. Edits/deletions append positive or negative adjustments and redistribute the allowance when necessary.
- Moving an event to a different date recalculates both dates.
- New successful adds alone mark challenge dates, counted on the day they are added rather than their event date. Editing or deleting does not create or remove challenge activity; completed/failed challenges are final.
- Completed challenge rewards have a null source-log ID, are idempotent, contribute to lifetime XP and are excluded from weekly XP.
- Legacy meals with missing macros show incomplete nutrition; unknown values are not presented as measured zeroes. Legacy activity records need explicit reference details before earning new-rule activity XP. Old per-log XP fields are retained only for compatibility and are not used for current totals.

## Server integration

The frontend calls the authenticated Spring API through `/api`. The proxy strips
that prefix before forwarding the request. Domain data is owned by the server;
`frontend:mock` is a separate, explicit mode for browser-local walkthroughs.

| Frontend responsibility | Backend integration |
| --- | --- |
| Sign in and session recovery | `/csrf`, `/login`, `/logout`, `/user` |
| Profile and nutrition-target history | `/user/profile` and user target endpoints |
| Food and activity logs | `/log` |
| Photo and item-list estimation | `/food/vision`, `/food/calories` |
| XP totals, history, and levels | `/xp` |
| Streak acceptance, progress, and history | `/streak-challenge` |
| Friends, requests, and activity feed | `/friendships` |
| Shared activities and meals | `/invitations` |
| Weekly competition | `/competition` |
| Claimable quests | `/quests` |
| Reference catalogues | `/references` |

The shared API client sends CSRF headers on state changes. Server validation
remains authoritative for ownership, duplicate logs, edit windows, XP caps, and
challenge progress.

## Interaction rules

- A challenge starts when accepted. Only successful food or activity additions mark an active day; backdating a log cannot fill a missed day.
- The user can have one ongoing challenge. Completion grants 15/40/100 XP for 10/25/50 days, respectively.
- Food and activity edits moving an event between dates recalculate XP for both dates.
- Missing nutrition values are shown as incomplete data. AI estimates are reviewed before saving.
- Invitations have their own acceptance and completion flow; the optional completion photo is stored by the backend.
- The admin entry point is `/admin`, with role checks enforced on the backend's `/admin/**` routes.

## Verification

`npm test` covers nutrition bands, missing macros, activity caps and redistribution,
cross-date edits, duplicate detection, the 48-hour boundary, challenge progress,
weekly reward exclusions, ranking ties, target history, and avatar unlocks.
`npm run build` checks TypeScript and produces the application bundle.

Backend API and workflow tests live in `backend/src/test/`; see the
[backend test guide](../../backend/tests/README.md). These automated suites do
not replace a browser walkthrough of responsive layouts, uploads, and timers.
