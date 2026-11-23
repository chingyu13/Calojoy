# Nutrition Balance and Food-Related XP

Food logging is evaluated against the user's daily calorie and nutrition-balance targets, not against meal labels.

```mermaid
flowchart TD
    A[Valid FOOD_LOG changes] --> B[Read item nutrition totals]
    B --> C[Read user's latest nutrition target]
    C --> D[Evaluate daily calories and nutrition balance]
    D --> E{Product-defined bonus or adjustment?}
    E -->|Yes| F[Write XP_TRANSACTION]
    E -->|No| G[No XP change]
```

## Tables / columns used

- `FOOD_LOG`, `FOOD_LOG_ITEM`
- `USER.latest_nutrition_at`, `USER_NUTRITION_TARGET`
- `XP_TRANSACTION`: `user_id`, `source_type`, `food_log_id`, `activity_log_id`, `points`, `event_date`, `created_at`

## MVP nutrition-balance rule

For each user and `event_date`, sum calories, protein, carbohydrates, and fat across non-deleted food-log items. Compare those totals with the user's target for the day.

| Metric | In-target band |
|---|---:|
| Calories | 80% to 110% of target |
| Protein | 80% to 140% of target |
| Carbohydrates | 80% to 120% of target |
| Fat | 80% to 120% of target |

Award a maximum of **11 XP per user per day**:

| Condition | XP |
|---|---:|
| Daily calories are in band | 5 |
| Daily protein is in band | 2 |
| Daily carbohydrates are in band | 2 |
| Daily fat is in band | 2 |

- Write or adjust one daily `NUTRITION_BONUS` transaction to equal the current total. It may therefore be 0, 2, 4, 5, 6, 7, 9, or 11 XP.
- Because `NUTRITION_BONUS` represents the user's aggregated daily nutrition result rather than one food log, both `food_log_id` and `activity_log_id` are NULL.
- If a metric is outside its band, show one simple in-app suggestion based on the lowest macro percentage: protein -> lean protein; carbohydrates -> whole grains/fruit; fat -> nuts, seeds, or avocado. Do not claim a fibre deficiency because fibre is not stored in the current schema.
- Do not award separate suggestion XP in the MVP; the user receives the normal incremental score when a later add action improves the balance.
- Re-evaluate and adjust the daily transaction after food edits/deletions so the ledger represents the final valid state.

This keeps the calculation simple and prevents the "20 eggs" case from earning carbohydrate or fat balance points.


## User Flow

### Scenario — Nutrition progress changes after food logging

1. User confirms a food log.
2. System recalculates the user's accumulated nutrition intake for the relevant day.
3. System compares current intake with the user's current USER_NUTRITION_TARGET:
   - Calories
   - Protein
   - Carbohydrates
   - Fat
4. System calculates the nutrition achievement / balance score.
5. System calculates the XP difference caused by the new food log.
6. Create an XP_TRANSACTION when applicable.

### UI feedback

After confirmation, show a compact result panel.

Example:

**Food Logged**

`+7 XP`

`Nutrition progress today`

- Calories: `1,420 / 1,850 kcal`
- Protein: `68 / 80 g`
- Carbs: `155 / 210 g`
- Fat: `42 / 62 g`

Show progress bars for each nutrition target.

7. Include a short contextual message such as:
   - `Protein is close to your daily target.`
   - `You still have room for carbohydrates today.`
   - `Your overall intake is becoming more balanced.`

8. Buttons:
   - `Done`
   - `View Nutrition`

---

### Important UI behaviour

XP should not be presented as:
- Breakfast XP
- Lunch XP
- Dinner XP
- Number of food logs

XP should reflect progress toward the user's nutrition targets.

Logging more food does not automatically mean earning more XP.

If additional food moves the user's nutrition further away from the balanced target, the XP change may be lower or may cause an adjustment depending on the scoring rule.
