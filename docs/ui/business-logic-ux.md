# Calojoy UI and business-rule alignment

This update was based on every document in `docs/business_logic`, `docs/db/Tables_with_def.md`, and both supplied reference CSVs. It changes the existing React website; it does not replace the Spring backend or publish a separate site.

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

## Explicit implementation assumptions

These decisions fill gaps in the current documents and should be confirmed before server implementation:

1. One ongoing challenge at a time. A challenge begins on acceptance date, and consecutive progress starts on that date.
2. A challenge day counts on the date the add happens, not the log's event date, so backdating cannot fill a missed day. A whole day without an add fails the challenge.
3. A completion's date is the last required active date, which is the day of the add that completes it.
4. A duplicate activity means the same reference activity at the same event instant for the same user. The backend must enforce the final duplicate definition atomically.
5. Nutrition uses the latest known target for an event's calendar day. The earliest known target is used when backdating before the first local snapshot. Changes later in the same day apply to that whole day. Profile saves that do not change nutrition inputs retain the existing target.
6. Activity caps are interpreted literally as point caps in the documented formula, even where the CSV column name could also be read as a maximum measured value.
7. Detailed challenge rules specify 15/40/100 XP and are used here. `_overview.md` still says challenge rewards require confirmation; this discrepancy remains a product decision.

## Backend boundaries

The current controller provides accounts and profiles, but no food-log, activity-log, XP, challenge, friendship, location-list or competition APIs.

- Food, activity, XP, challenges and target history remain scoped to the account in this browser's existing local store. They are not cross-device data or authoritative competitive scores. UI banners and the profile data section disclose this.
- Profile saves still use the existing `/users/profile` endpoint. The backend accepts free-text `location`, not the final schema's `city_id`. The city field is therefore a required text input pending the real LOCATION catalog; no fake IDs, cities or timezones have been invented.
- Dates use the device timezone until LOCATION-backed timezone support exists. Weekly local previews use Monday as the start; actual group ranking displays the server's assigned `weekStartAt`.
- Local row IDs and reference activity names are UI identifiers. Server integration must supply the final schema's IDs and preserve authenticated ownership.
- AI food endpoints currently provide calories and portion estimates without macros. The user must complete missing nutrition before saving; ml are never silently treated as grams.
- The food and activity reference JSON snapshots are generated from the supplied CSVs. Refresh them when the reference tables change.
- Friends and ranking are deliberately unavailable by default. Their empty, loading, failure, pending, accepted and ranking views are implemented behind `VITE_COMMUNITY_ENABLED=true`. Do not enable this flag until the contract below exists.
- No network-based community actions were executed while developing this update.

## Proposed community API contract

All routes are relative to the existing authenticated API base. This is a proposed frontend integration contract, not a claim that these endpoints exist.

| Method and path | Contract |
|---|---|
| GET `/friendships` | Array of `{ id, requester: { userId, name }, receiver: { userId, name }, status }` |
| GET `/users/search?q=…` | Array of `{ userId, name }`; exclude current user and respect account privacy |
| POST `/friendships` | `{ receiverId }`; server rejects self and duplicate active pairs in either direction; handles contrary requests atomically |
| POST `/friendships/:id/response` | `{ status: 'ACCEPTED' \| 'REJECTED' }`; only receiver can respond |
| GET `/friendships/activity` | Accepted friends' non-deleted activity logs created in the last 7 days, newest first, max 30: `[{ activityLogId, friend: { userId, name }, activityName, detail1Value, detail1Unit, caloriesBurned, eventAt, createdAt }]` |
| GET `/competition/current` | `null` while unassigned, or `{ groupId, weekStartAt, members: [{ userId, name, points }] }`; points must be server-ledger weekly sums excluding challenge bonuses |

The server must also supply persistence and authorization for logging, target history, challenge evaluation and weekly assignment. UI-side checks do not substitute for server validation or database constraints. Server profile/target updates must insert the history row and update the current pointer atomically, which the current backend does not yet implement.

## Verification

`npm test` runs the business-rule regression suite using the existing TypeScript dependency and Node's test runner. It covers nutrition band boundaries, missing macros, daily bonus updates, fractional activity points and caps, cap redistribution, cross-date edits, duplicate detection, the 48-hour boundary, challenge progress, reward exclusion, ranking ties and target history.

`npm run build` checks TypeScript and creates the production build. Browser interaction/visual testing and end-to-end backend tests were not performed in this task. A local preview was opened; the existing account and profile backend is required to sign in.
