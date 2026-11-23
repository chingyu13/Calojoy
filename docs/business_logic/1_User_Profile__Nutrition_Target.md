# User Profile and Nutrition Target

```mermaid
flowchart TD
    A[Create or update USER] --> B{Nutrition inputs changed?}
    B -->|No| C[Update USER.updated_at]
    B -->|Yes| D[Update USER.updated_at]
    D --> E[Calculate a new nutrition target]
    E --> F[Insert USER_NUTRITION_TARGET history row]
    F --> G[Set USER.latest_nutrition_at in the same transaction]
```

## Tables / columns used

### USER
- `user_id`, `bio_gender`, `date_of_birth`, `height_cm`, `weight_kg`, `goal`
- `updated_at`, `latest_nutrition_at`

### USER_NUTRITION_TARGET
- `user_id`, `calculated_at`
- `weekly_calorie_burn_target_kcal`, `daily_calorie_intake_target_kcal`
- `daily_protein_g`, `daily_carbs_g`, `daily_fat_g`

## Rules

- Recalculate when `bio_gender`, `date_of_birth`, `height_cm`, `weight_kg`, or `goal` changes.
- `goal` is one of `INCREASE_MUSCLE`, `LOSE_WEIGHT`, `GAIN_WEIGHT`, `NUTRITION_BALANCE`. It is optional on `PUT /user/profile`: omitted keeps the current goal, and a user with no stored goal is treated as `NUTRITION_BALANCE`.
- The goal scales the maintenance intake (`BMR * 1.2`) and picks the protein, fat and weekly-burn ratios. The full formula and factor table are in [Tables_with_def.md](../db/Tables_with_def.md#calculation-formula).

| Goal | Daily intake | Protein | Fat share | Weekly burn |
| --- | --- | --- | --- | --- |
| Nutrition balance | maintenance × 1.00 | 0.8 g/kg | 30% | 10% of intake × 7 |
| Lose weight | maintenance × 0.85 | 1.6 g/kg | 25% | 20% of intake × 7 |
| Gain weight | maintenance × 1.15 | 1.2 g/kg | 30% | 10% of intake × 7 |
| Increase muscle | maintenance × 1.10 | 2.0 g/kg | 25% | 15% of intake × 7 |

Carbohydrates fill the remaining calories: `(intake - protein*4 - fat*9) / 4`.
- Retain historical targets and atomically set `PROFILE.latest_nutrition_at` to the inserted target.



## User Flow



### Scenario 1 — First-time onboarding

1. User registers or signs in for the first time.
2. System opens the **Profile Setup** page. *(Backend sent LOCATION table (country, city, city_id))*
3. Show the following fields:
  - Name
  - Biological Gender
  - Date of Birth
  - Height (cm)
  - Weight (kg)
  - Goal (dropdown: Increase muscle, Lose weight, Gain weight, Nutrition balance; defaults to Nutrition balance)
  - Country (dropdown)
  - City (dropdown)
4. User fills in all required fields.
5. User clicks **Continue**.
6. Frontend validates the input.
  - If any required field is missing or invalid, show an inline error under that field.
  - Do not proceed until all required values are valid.
7. Show a short loading state:
  - a rotating circle animation
  - `Calculating your recommended targets...`
8. Backend:
  - creates the USER record
  - calculates the initial nutrition/activity targets
  - creates USER_NUTRITION_TARGET
  - updates USER.latest_nutrition_at
9. Frontend: Go to **Your starting plan** screen.
10. Display a Goal dropdown (Increase muscle / Lose weight / Gain weight / Nutrition balance), preselected with the goal chosen in step 3 (Nutrition balance by default). Switching it recalculates the targets below instantly with the same formula as the backend.
11. Display:
  - Daily calorie intake target
    - Daily protein target
    - Daily carbohydrate target
    - Daily fat target
    - Weekly activity calorie-burn target
12. Show a short explanation:
  - `Calculated from your profile and goal. These update when goal, sex, birthday, height or weight change.`
13. User clicks **Continue to Home**.
14. If the goal was changed on this screen, save it with `PUT /user/profile`; the backend recalculates and stores a new USER_NUTRITION_TARGET row. On failure, show the error and stay on the screen.
15. Navigate to Home.

---



### Scenario 2 — User updates profile information

1. User taps **Profile** in the menu bar.
2. Existing values are pre-filled.
3. User edits one or more fields.
4. User clicks **Save Changes**.
5. If only non-calculation fields change, such as name or mobile:
  - save the changes
  - show a small success message:
    - `Profile updated.`
6. If goal, biological gender, date of birth, height, or weight changes:
  - save the profile changes
  - show loading state:
    - a rotating circle animation
    - `Updating your recommended targets...`
7. Backend recalculates the targets and creates a new USER_NUTRITION_TARGET version.
8. Show a confirmation popup:
  **Targets Updated**
   `Your recommended nutrition and activity targets have been recalculated based on your updated profile.`
   Buttons:
  - `View New Targets`
  - `Close`
9. If user selects **View New Targets**, open the target summary screen.

