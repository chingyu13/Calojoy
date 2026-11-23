# Calojoy Database Tables - Final Version

This is the editable Markdown source transcribed from the former `Tables_with_def.pdf`.

## 1. USER (`users`)


| Field                 | Type             | Constraint / description                                                             |
| --------------------- | ---------------- | ------------------------------------------------------------------------------------ |
| `user_id`             | BIGINT           | PK                                                                                   |
| `username`            | VARCHAR(25)      | UNIQUE, NOT NULL                                                                     |
| `email`               | VARCHAR(255)     | UNIQUE, NOT NULL; valid email format                                                 |
| `password_hash`       | VARCHAR(255)     | NOT NULL                                                                             |
| `name`                | VARCHAR(100)     | NOT NULL                                                                             |
| `mobile`              | VARCHAR(30)      | NULL                                                                                 |
| `bio_gender`          | VARCHAR(20)      | NOT NULL; `FEMALE` or `MALE`                                                         |
| `date_of_birth`       | DATE             | NOT NULL                                                                             |
| `height_cm`           | DOUBLE PRECISION | NOT NULL; `0 < height_cm <= 250`                                                     |
| `weight_kg`           | DOUBLE PRECISION | NOT NULL; `0 < weight_kg <= 250`                                                     |
| `goal`                | VARCHAR(30)      | `INCREASE_MUSCLE`, `LOSE_WEIGHT`, `GAIN_WEIGHT` or `NUTRITION_BALANCE`; NULL (legacy rows) is read as `NUTRITION_BALANCE` |
| `is_admin`            | BOOLEAN          | NULL; TRUE only for the seeded admin account ([12_Admin](../business_logic/12_Admin.md)) |
| `city_id`             | BIGINT           | FK -> `LOCATION.city_id`, NOT NULL                                                   |
| `created_at`          | TIMESTAMP        | NOT NULL                                                                             |
| `updated_at`          | TIMESTAMP        | NOT NULL; >= `latest_nutrition_at`                                                   |
| `latest_nutrition_at` | TIMESTAMP        | NULL; composite FK with `user_id` -> `USER_NUTRITION_TARGET(user_id, calculated_at)` |


Stores personal details and nutrition inputs. On creation, calculate/insert the initial target and set `latest_nutrition_at`. When `bio_gender`, `date_of_birth`, `height_cm`, `weight_kg`, or `goal` changes, calculate a new target and update its pointer in the same transaction.

## 3. USER_NUTRITION_TARGET


| Field                              | Type             | Constraint / description  |
| ---------------------------------- | ---------------- | ------------------------- |
| `user_id`                          | BIGINT           | PK, FK -> `users.user_id` |
| `calculated_at`                    | TIMESTAMP        | PK                        |
| `weekly_calorie_burn_target_kcal`  | DOUBLE PRECISION | NOT NULL; 0 to 20000      |
| `daily_calorie_intake_target_kcal` | DOUBLE PRECISION | NOT NULL; > 0 to 10000    |
| `daily_protein_g`                  | DOUBLE PRECISION | NOT NULL; > 0 to 1000     |
| `daily_carbs_g`                    | DOUBLE PRECISION | NOT NULL; > 0 to 1500     |
| `daily_fat_g`                      | DOUBLE PRECISION | NOT NULL; > 0 to 1000     |




### Calculation formula

```text
age = today - date_of_birth
BMR (Male) = 10 * weight_kg + 6.25 * height_cm - 5 * age + 5
BMR (Female) = 10 * weight_kg + 6.25 * height_cm - 5 * age - 161
maintenance_kcal = BMR * 1.2
daily_calorie_intake_target_kcal = round(maintenance_kcal * intake_factor)
weekly_calorie_burn_target_kcal = round(daily_calorie_intake_target_kcal * weekly_burn_share * 7)
daily_protein_g = round(weight_kg * protein_g_per_kg, 2)
daily_fat_g = round(daily_calorie_intake_target_kcal * fat_share / 9, 2)
daily_carbs_g = (daily_calorie_intake_target_kcal - daily_protein_g * 4 - daily_fat_g * 9) / 4
```

Factors by `users.goal` (backend `NutritionGoal` enum, mirrored in `frontend/src/services/nutrition.ts`):

| `goal`              | `intake_factor` | `protein_g_per_kg` | `fat_share` | `weekly_burn_share` | Rationale |
| ------------------- | --------------- | ------------------ | ----------- | ------------------- | --------- |
| `NUTRITION_BALANCE` | 1.00            | 0.8                | 0.30        | 0.10                | Maintenance; same numbers as the original formula |
| `LOSE_WEIGHT`       | 0.85            | 1.6                | 0.25        | 0.20                | ~15% deficit (stays above BMR), higher protein to keep muscle, double activity |
| `GAIN_WEIGHT`       | 1.15            | 1.2                | 0.30        | 0.10                | ~15% surplus |
| `INCREASE_MUSCLE`   | 1.10            | 2.0                | 0.25        | 0.15                | Lean surplus with high protein and more training |

Retain historical target records.

## 3. STREAK_CHALLENGE


| Field                  | Type        | Constraint / description                      |
| ---------------------- | ----------- | --------------------------------------------- |
| `streak_challenge_id`  | BIGINT      | PK                                            |
| `user_id`              | BIGINT      | FK -> `users.user_id`, NOT NULL               |
| `started_at`           | DATE        | NOT NULL                                      |
| `app_last_active_date` | DATE        | NULL                                          |
| `app_streak_target`    | BIGINT      | NOT NULL; `10`, `25`, or `50`                 |
| `status`               | VARCHAR(10) | NOT NULL; `ONGOING`, `COMPLETED`, or `FAILED` |
| `completed_at`         | DATE        | NULL                                          |


Create only when accepted. The table records food/activity app activity; stop calculating `app_last_active_date` after completion or failure.

## 4. FRIENDSHIP


| Field                         | Type        | Constraint / description                    |
| ----------------------------- | ----------- | ------------------------------------------- |
| `friendship_id`               | BIGINT      | PK                                          |
| `requester_id`, `receiver_id` | BIGINT      | FK -> `users.user_id`                       |
| `status`                      | VARCHAR(20) | NOT NULL; `PENDING`, `ACCEPTED`, `REJECTED` |
| `created_at`                  | TIMESTAMP   | NOT NULL                                    |
| `status_update_at`            | TIMESTAMP   | NULL                                        |


Requester and receiver must differ. Only one active relationship/request may exist per pair. A contrary request is accepted by updating its status and `status_update_at`.

## 5. CURRENT_GROUP


| Field           | Type      | Constraint / description  |
| --------------- | --------- | ------------------------- |
| `group_id`      | BIGINT    | NOT NULL                  |
| `user_id`       | BIGINT    | PK, FK -> `users.user_id` |
| `last_group_id` | BIGINT    | NULL                      |
| `week_start_at` | TIMESTAMP | NOT NULL                  |


Stores current weekly assignments. Run weekly for eligible users; one batch shares `week_start_at`. `(group_id, user_id)` is the composite PK. Use `last_group_id` to reduce repeated grouping and give friendships higher grouping weight. Update as one batch.

use user_id as PK to make sure each user would only have at most one group at a time.

## 6. LOCATION


| Field      | Type         | Constraint / description |
| ---------- | ------------ | ------------------------ |
| `city_id`  | BIGINT       | PK                       |
| `country`  | VARCHAR(50)  | NOT NULL                 |
| `city`     | VARCHAR(100) | NOT NULL                 |
| `timezone` | VARCHAR(100) | NOT NULL                 |


Manual-maintenance table.

## 7. FOOD_LOG


| Field                                  | Type      | Constraint / description |
| -------------------------------------- | --------- | ------------------------ |
| `food_log_id`                          | BIGINT    | PK                       |
| `user_id`                              | BIGINT    | FK -> `users.user_id`    |
| `event_at`, `created_at`, `updated_at` | TIMESTAMP | NOT NULL                 |
| `deleted_at`                           | TIMESTAMP | NULL                     |


One log is one logging action and can contain multiple foods. `event_at` is consumption time; `created_at` is entry time. Soft deletion supports audit and XP rollback.

## 8. FOOD_LOG_ITEM


| Field                           | Type             | Constraint / description                                |
| ------------------------------- | ---------------- | ------------------------------------------------------- |
| `food_log_item_id`              | BIGINT           | PK                                                      |
| `food_log_id`                   | BIGINT           | FK -> `FOOD_LOG.food_log_id`, NOT NULL                  |
| `food_id`                       | BIGINT           | FK -> `FOOD_REFERENCE.food_id`, NULL                    |
| `food_name`                     | VARCHAR(150)     | NOT NULL                                                |
| `weight_g`, `calories`          | DOUBLE PRECISION | NOT NULL; 0 to 20000                                    |
| `protein_g`, `carbs_g`, `fat_g` | DOUBLE PRECISION | NOT NULL; 0 to 5000                                     |
| `nutrition_source`              | VARCHAR(50)      | NOT NULL; `DB`, `AI`, `MANUAL`, `EXTERNAL_API`, `OTHERS` |


`food_id` can be NULL for nutrition supplied by AI/API that is not in the reference table.

## 9. FOOD_REFERENCE


| Field                                                      | Type             | Constraint / description                                |
| ---------------------------------------------------------- | ---------------- | ------------------------------------------------------- |
| `food_id`                                                  | BIGINT           | PK                                                      |
| `food_name`                                                | VARCHAR(150)     | UNIQUE, NOT NULL                                        |
| `kcal_per_100g`                                            | DOUBLE PRECISION | NOT NULL, >= 0                                          |
| `protein_g_per_100g`, `carbs_g_per_100g`, `fat_g_per_100g` | DOUBLE PRECISION | NOT NULL, >= 0                                          |
| `source`                                                   | VARCHAR(50)      | NOT NULL; `DB`, `AI`, `MANUAL`, `EXTERNAL_API`, `OTHERS` |
| `created_at`, `updated_at`                                 | TIMESTAMP        | NOT NULL                                                |




## 10. ACTIVITY_LOG


| Field                                  | Type             | Constraint / description               |
| -------------------------------------- | ---------------- | -------------------------------------- |
| `activity_log_id`                      | BIGINT           | PK                                     |
| `user_id`                              | BIGINT           | FK -> `users.user_id`                  |
| `activity_id`                          | BIGINT           | FK -> `ACTIVITY_REFERENCE.activity_id` |
| `detail1_value`                        | DOUBLE PRECISION | NOT NULL; > 0                          |
| `detail2_value`                        | DOUBLE PRECISION | NULL; >= 0                             |
| `calories_burned`                      | DOUBLE PRECISION | NULL; > 0 to 50000                     |
| `event_at`, `created_at`, `updated_at` | TIMESTAMP        | NOT NULL                               |
| `deleted_at`                           | TIMESTAMP        | NULL                                   |


Dynamic details come from `ACTIVITY_REFERENCE`; e.g. jogging has distance as detail 1 and duration as detail 2. Soft deletion supports XP rollback.

## 11. ACTIVITY_REFERENCE


| Field                                                | Type             | Constraint / description |
| ---------------------------------------------------- | ---------------- | ------------------------ |
| `activity_id`                                        | BIGINT           | PK                       |
| `activity_name`                                      | VARCHAR(100)     | UNIQUE, NOT NULL         |
| `detail1_name`, `detail1_unit`                       | VARCHAR          | NOT NULL                 |
| `detail1_point_per_unit`, `detail1_max_scored_value` | DOUBLE PRECISION | NOT NULL; > 0            |
| `detail2_name`, `detail2_unit`                       | VARCHAR          | NULL                     |
| `detail2_point_per_unit`, `detail2_max_scored_value` | DOUBLE PRECISION | NOT NULL; reserved as 0 because detail 2 does not award XP |
| `created_at`, `updated_at`                           | TIMESTAMP        | NOT NULL                 |


The activity list and dynamic fields are controlled by Calojoy. The UI reads labels and units instead of hard-coding them.

## 12. XP_TRANSACTION


| Field               | Type             | Constraint / description                                                                                                    |
| ------------------- | ---------------- | --------------------------------------------------------------------------------------------------------------------------- |
| `xp_transaction_id` | BIGINT           | PK                                                                                                                          |
| `user_id`           | BIGINT           | FK -> `users.user_id`                                                                                                       |
| `source_type`       | VARCHAR(30)      | NOT NULL; `FOOD`, `ACTIVITY`, `NUTRITION_BONUS`, `SUGGESTION_BONUS`, `STREAK_CHALLENGE_BONUS`, `FOOD_EDIT`, `ACTIVITY_EDIT` |
| `activity_log_id`     | BIGINT           | FK -> `ACTIVITY_LOG.activity_log_id`, NULL                                                                                  |
| `food_log_id`         | BIGINT           | FK -> `FOOD_LOG.food_log_id`, NULL                                                                                          |
| `points`            | DOUBLE PRECISION | NOT NULL; -10000 to 10000 (exclusive)                                                                                       |
| `event_date`        | DATE             | NOT NULL                                                                                                                    |
| `created_at`        | TIMESTAMP        | NOT NULL                                                                                                                    |


This ledger is the XP source of truth. Points can be decimal or negative after edits/deletions.

- `ACTIVITY` and `ACTIVITY_EDIT` transactions set `activity_log_id` and leave `food_log_id` NULL.
- `FOOD` and `FOOD_EDIT` transactions set `food_log_id` and leave `activity_log_id` NULL.
- `NUTRITION_BONUS`, `SUGGESTION_BONUS`, and `STREAK_CHALLENGE_BONUS` transactions leave both log IDs NULL.
- `activity_log_id` and `food_log_id` must not both be non-NULL in the same transaction.

## 13. QUEST

| Field        | Type             | Constraint / description                 |
| ------------ | ---------------- | ---------------------------------------- |
| `quest_id`   | BIGINT           | PK                                       |
| `action`     | VARCHAR(20)      | NOT NULL; `OPEN_APP` or `WALK_30_MIN`    |
| `points`     | DOUBLE PRECISION | NOT NULL; XP for completing it           |
| `created_at` | TIMESTAMP        | NOT NULL                                 |
| `expires_at` | TIMESTAMP        | NOT NULL; claims after this are refused  |

Sent from the admin panel ([12_Admin](../business_logic/12_Admin.md)).

## 14. QUEST_TARGET

| Field             | Type      | Constraint / description          |
| ----------------- | --------- | --------------------------------- |
| `quest_target_id` | BIGINT    | PK                                |
| `quest_id`        | BIGINT    | FK -> `QUEST.quest_id`, NOT NULL  |
| `user_id`         | BIGINT    | FK -> `users.user_id`, NOT NULL   |
| `completed_at`    | TIMESTAMP | NULL until the user claims it     |

A claim writes one `SUGGESTION_BONUS` row to `XP_TRANSACTION`.
