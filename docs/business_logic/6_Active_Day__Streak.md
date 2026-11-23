# Streak Challenge

`STREAK_CHALLENGE` replaces the retired always-on Active Day / user-streak feature.

```mermaid
flowchart TD
    A[User accepts a challenge] --> B[Create STREAK_CHALLENGE]
    C[Food or activity recorded] --> D[Evaluate active-date progress for ongoing challenges]
    B --> D
    D --> E{Target achieved or challenge failed?}
    E -->|Achieved| F[Set completed and complete_at]
    E -->|Failed| G[Set failed]
    F --> H[Apply product-defined reward]
```

## Table / columns used

- `streak_challenge_id`, `user_id`, `started_at`, `app_last_active_date`
- `app_streak_target` (`10`, `25`, `50`), `status`, `complete_at`

## Rules

- Create a row only when a user accepts a challenge.
- One challenge at a time: `PUT /streak-challenge` returns **409 Conflict** while the user's `ONGOING` challenge is still alive. The server first expires a challenge whose streak already broke (sets it `FAILED`), so a new one can start right after a missed day. It never fails a live challenge to make room.
- A successful **add** of food or activity marks **the day it is added** (server date) as app-active, stored in `app_last_active_date`. The log's `event_date` does not matter, so a backdated add never fills a missed day.
- The challenge fails once a whole day passes with no add: no add on `started_at` itself, or no add on the day after `app_last_active_date`.
- It completes on the add that lands on `started_at + app_streak_target - 1`; `complete_at` is that date.
- Editing or deleting an existing record does not create app activity.
- Stop calculating activity after it becomes `COMPLETED` or `FAILED`.
- On completion, write one `XP_TRANSACTION` with `source_type = STREAK_CHALLENGE_BONUS`, both `activity_log_id` and `food_log_id` set to NULL, and `event_date = complete_at`.
- Completion rewards are: 10-day challenge = **15 XP**; 25-day challenge = **40 XP**; 50-day challenge = **100 XP**.


## User Flow

### Scenario 1 — User receives a streak challenge offer

Challenges have no page of their own; they arrive as a notification.

1. User opens Home.
2. The user is eligible when they have no `ONGOING` challenge.
3. If eligible and the offer is due, pop up the offer on Home. The offer is always listed on the **Notifications** page (the **Alerts** tab in the bottom menu; its badge counts the offer, incoming friend invites and unread feed items), so the user can accept from either place:

**Start a Streak Challenge?**

`Build a consistent logging habit by staying active in Calojoy every day.`

Available options:
- `10 Days`
- `25 Days`
- `50 Days`

Buttons:
- `Not Now`
- `Start Challenge`

4. **Not Now** closes the popup and hides it for a random 1–3 days (stored per user in the browser). The offer stays on Notifications.
5. User selects one target and clicks **Start Challenge**.
6. Create STREAK_CHALLENGE:
   - user_id
   - started_at
   - app_streak_target
   - status = ONGOING
7. Show success screen:

**10-Day Challenge Started**

`Day 1 of 10`

`Log food or activity each day to keep your streak going.`

---

### Scenario 2 — Ongoing challenge

1. Home shows a small streak pill in the Daily Fitness card (tapping it opens Notifications). The full streak card with the day calendar is on Notifications and in Ranking → **My XP**:

`🔥 6 / 10 days`

`Keep your streak alive today.`

2. User records at least one valid food or activity event.
3. System updates the challenge's latest active date.
4. Streak card updates.

Example:

`🔥 7 / 10 days`

5. If target has not been reached:
   - challenge remains `ONGOING`.

---

### Scenario 3 — Challenge completed

1. User reaches the selected streak target.
2. System changes status to `COMPLETED`.
3. Set completed_at.
4. The next time the user opens Home, show a celebration modal once (remembered per challenge in the browser):

**Challenge Complete 🎉**

`You completed a 10-day streak and earned 15 XP.`

Buttons:
- `View Progress` (opens Ranking → My XP)
- `Done`

5. The completed challenge remains in the user's challenge history, and a `Challenge complete` item appears in the Notifications feed.

---

### Scenario 4 — Challenge failed

1. User breaks the challenge according to the streak rule.
2. System changes status to `FAILED`.
3. Do not delete the challenge record.
4. The next time the user opens Home, show a modal once (remembered per challenge in the browser):

**Streak Ended**

`Your 25-day challenge ended at Day 13. You can start another one from Notifications.`

Button:
- `Close`

5. A `Your streak ended` item appears in the Notifications feed, and a new offer is available there right away.
6. Previous challenges remain visible under **Previous challenges** in Ranking → My XP.
7. If both a result and an offer are due, the result modal shows first; the offer can pop up after it.

Example history:

- 25 Days — Failed — 12 days completed
- 10 Days — Completed
