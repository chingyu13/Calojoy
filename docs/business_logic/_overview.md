# Calojoy Business Logic Overview

[`docs/db/Tables_with_def.md`](../db/Tables_with_def.md) is the current source of truth for the Calojoy data model. This folder records flows supported by that design; retired meal-based Food XP, Active Day, and `COMPETITION_GROUP` / `GROUP_MEMBER` flows are removed.

```mermaid
flowchart LR
    A[User profile] --> B[Nutrition targets]
    C[Food log] --> D[Nutrition-balance evaluation]
    E[Activity log] --> F[Activity XP calculation]
    D --> G[XP transaction ledger]
    F --> G
    H[Accepted streak challenge] --> I[Challenge progress]
    I --> G
    J[Friendship] --> K[Current weekly group assignment]
```

## Documents

- [1. User Profile and Nutrition Target](./1_User_Profile__Nutrition_Target.md)
- [2. Food Log](./2_Food_Log.md)
- [3. Nutrition Balance and Food-Related XP](./3_Food_XP.md)
- [4. Activity Log and XP](./4_Activity_Log__XP.md)
- [5. Edit / Delete and XP Recalculation](./5_Edit_Delete__XP_Recalculation.md)
- [6. Streak Challenge](./6_Active_Day__Streak.md)
- [7. XP Ledger and Level](./7_Level.md)
- [8. Friendship](./8_Friendship.md)
- [9. Current Weekly Group Assignment](./9_Weekly_Competition_Assignment.md)
- [10. Weekly Ranking](./10_Weekly_Ranking.md)
- [11. Security](./11_Security.md)
- [12. Admin Panel](./12_Admin.md)

## Explicitly unspecified in the current DB definition

The schema itself does not define nutrition-balance XP, challenge-completion XP, level, or ranking formulas. The domain rules supplement the schema. Implemented challenge rewards are 15 XP for 10 days, 40 XP for 25 days, and 100 XP for 50 days; see [Streak Challenge](./6_Active_Day__Streak.md).
