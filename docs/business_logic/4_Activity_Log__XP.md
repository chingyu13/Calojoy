# Activity Log and XP

```mermaid
flowchart TD
    A[User submits activity] --> B{Event time valid?}
    B -->|No| X[Reject]
    B -->|Yes| C{Duplicate activity?}
    C -->|Yes| Y[Reject duplicate]
    C -->|No| D[Create ACTIVITY_LOG]
    D --> E[Read ACTIVITY_REFERENCE scoring]
    E --> F[Calculate XP from configured detail values]
    F --> G[Write XP_TRANSACTION]
```

## Tables / columns used

- `ACTIVITY_LOG`: `activity_id`, `detail1_value`, `detail2_value`, `calories_burned`, `event_at`, timestamps, `deleted_at`
- `ACTIVITY_REFERENCE`: field labels/units plus the `detail1` point-per-unit and cap; detail 2 is non-scoring metadata
- `XP_TRANSACTION`: `user_id`, `source_type`, `activity_log_id`, `food_log_id`, `points`, `event_date`

## Rules

- The activity form is driven by `ACTIVITY_REFERENCE` and only supports predefined activities.
- A duplicate is the same activity at the same `event_at` as another non-deleted log of the user. Create and edit reject it with 409 `This activity is already logged at that time. Edit the existing entry instead.`
- XP follows configured per-unit scoring and caps, not the retired `duration_minutes` tiers or 40-XP daily cap.
- Calculate activity XP from detail 1 only:

  ```text
  min(detail1_value * detail1_point_per_unit, detail1_max_scored_value)
  ```

- `detail2_value` can provide additional activity information for display or calorie estimation, but it does not award XP.
- `ACTIVITY` and `ACTIVITY_EDIT` transactions set `activity_log_id` and leave `food_log_id` NULL.

- Sum activity XP from all valid activity logs for a user and event date. Cap the awarded total at **60 XP per day**.
- When a new, edited, or deleted log changes the daily total, adjust the relevant `XP_TRANSACTION` records so the day's total remains at or below the cap.


## User Flow

### Entry point

1. User opens Home.
2. User clicks **Record Activity**.
3. Open the **Add Activity** screen.

### Select activity

4. Show an activity dropdown:
   - Jogging
   - Walking
   - Cycling
   - Swimming
   - Badminton
   - Jump Rope
   - Weight Training
   - Yoga
5. User selects an activity.
6. Frontend retrieves ACTIVITY_REFERENCE for the selected activity.
7. Dynamically render the activity-specific fields using:
   - detail1_name
   - detail1_unit
   - detail2_name
   - detail2_unit

Example — Jogging:

`Distance`
`[ 5.0           ] km`

`Duration`
`[ 30            ] minutes`

Example — Weight Training:

`Total Sets`
`[ 12            ] sets`

`Average Reps per Set`
`[ 10            ] reps`

Example — Badminton:

`Duration`
`[ 60            ] minutes`

`Player Mode`
`[ Singles      ▼ ]`

8. User enters the required information.
9. Optionally display estimated calories burned if available.
10. User clicks **Save Activity**.

### Validation

11. If required detail1 is empty or invalid:
    - show inline error
    - keep user on the form
12. If optional detail2 is empty:
    - allow submission if the activity does not require it.

### XP calculation

13. Backend saves ACTIVITY_LOG.
14. Calculate XP using the activity's scoring metric:

`XP = min(detail1_value × detail1_point_per_unit, detail1_max_scored_value)`

15. Create XP_TRANSACTION.
16. Show success modal:

**Activity Recorded**

`Jogging · 4 km`

`+20 XP` *(jogging scores 5 XP per km, capped at 20 XP, so 5 km also gives +20 XP)*

Optional:
`Estimated calories burned: 270 kcal`

Buttons:
- `Done`
- `View Activity`

17. Update:
    - total XP
    - level progress
    - weekly competition score
    - streak challenge state if relevant
