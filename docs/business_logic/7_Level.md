# XP Ledger and Level

`XP_TRANSACTION` is the source of truth for XP. Levels are calculated at read time from lifetime points; no level table is needed for the MVP.

## XP_TRANSACTION

- `xp_transaction_id`, `user_id`, `source_type`, `activity_log_id`, `food_log_id`
- `points`, `event_date`, `created_at`

## Rules

- XP can be decimal and negative for an edit/deletion adjustment.
- `activity_log_id` identifies an activity log and `food_log_id` identifies a food log. Both are nullable where no individual log applies, and they must not both be non-NULL in the same transaction.
- `lifetime_points = SUM(points)` for the user.
- `level = floor(max(lifetime_points, 0) / 250) + 1`; therefore 0-249 points is level 1, 250-499 is level 2, and so on.

## User Flow

### Normal state

1. Home header displays:
   - Current Level
   - Current XP
   - Progress bar to next level

Example:

`Level 4`
`175 / 250 XP`

[██████████████------]

2. Whenever an XP_TRANSACTION is created or adjusted:
   - recalculate lifetime XP
   - recalculate level
   - update progress bar

### Level-up scenario

3. If total XP crosses the next level threshold, show a modal:

**Level Up!**

`Level 4 → Level 5`

`You've reached 1,000 lifetime XP.`

Buttons:
- `Nice!`
- optional `View Progress`

4. Close modal and return user to the previous screen.

### XP reduction

5. If an edit/delete creates negative XP:
   - update total XP
   - update level if required
6. Do not show a celebratory popup.
7. Update the level/progress display normally.

### Current level rule

Every 250 lifetime XP = one level.

Example:
- 0–249 XP → Level 1
- 250–499 XP → Level 2
- 500–749 XP → Level 3
- 750–999 XP → Level 4
- 1,000–1,249 XP → Level 5
- 1,250–1,499 XP → Level 6

## Level Rewards: Profile Picture

The creature profile picture (`users.avatar`, `"mood:tone:x,y"`) unlocks options by level.
The backend enforces this on `PUT /user/avatar` (`AvatarRules.java`); the picker shows locked
options with their level (`avatarRewards.ts`). Keep the two tables in step.

| Level | Unlocks |
|---|---|
| 1 | Yellow; moods Calm, Curious, Excited; eyes look straight ahead |
| 2 | Colours Coral and Mint (3 colours) |
| 3 | Moods Proud and Surprised |
| 4 | Every preset colour and mood, plus the face creator (`mood = "x" + 8 base-36 dials`) |
| 5 | Any colour (`tone = "#rrggbb"`) and choosing where the eyes look |
| 6 | Rainbow (`tone = "rainbow"`), the top reward |

Rules:
- The default face (`avatar = NULL`) is always allowed.
- When XP goes down, the saved picture is kept as it is, even if it is above the new level.
- Editing only offers what the current level has: the picker starts from the default face
  when the saved picture is above the level, and a new pick with any part above the level
  is rejected.
- A locked part is rejected with `400 "Reach level N to unlock that look."`
- The level-up popup lists the rewards unlocked by the new level and links to Profile.
