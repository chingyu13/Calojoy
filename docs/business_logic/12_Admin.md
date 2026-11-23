# Admin Panel

```mermaid
flowchart TD
    A[Open /admin5619] --> B[Sign in as admin]
    B --> C[Stats]
    B --> D[Regroup now]
    B --> E[Send a quest]
    E --> F[QUEST + one QUEST_TARGET per user]
    F --> G[User claims in Alerts before it ends]
    G --> H[XP_TRANSACTION SUGGESTION_BONUS]
```

## Access

- `/admin5619` shows the normal login screen with a **Username** field and no Register button or Keep me signed in box. The admin account is username `admin`; its password comes from `ADMIN_PASSWORD` (default `1234567890123`).
- The backend creates the account on startup if it does not exist and marks it `users.is_admin = true`. Every `/admin/**` route needs that role; other users get 403.

## Stats (`GET /admin/stats`)

| Stat | Meaning |
| --- | --- |
| Users | All accounts except the admin, and how many saved a profile |
| Active users | Added a food or activity log in the last 7 days |
| Active groups | Distinct groups in the latest `current_group` week |
| Friendships | Count by status |
| Activity / food logs | Non-deleted logs added today and in the last 7 days |

## Regroup now (`POST /admin/regroup`)

Rebuilds this week's groups right away, including people who joined after Monday's batch. Last week's group stays as `last_group_id`, so repeats are still avoided. The Monday scheduler is unchanged.

## Quests (`POST /admin/quests`)

- **Do this:** `OPEN_APP` (claim it from Alerts) or `WALK_30_MIN` (log a walking activity with a duration of at least 30 minutes inside the window, then claim).
- **XP:** 1–100. **Within:** 1–1440 minutes from sending.
- **Send to:** everyone with a profile, or a `SELECT` whose first column is user ids (read-only; anything else is rejected).
- Each target can claim once before the quest ends. The reward is one `SUGGESTION_BONUS` XP transaction dated the claim day, so it counts toward level and weekly ranking.
