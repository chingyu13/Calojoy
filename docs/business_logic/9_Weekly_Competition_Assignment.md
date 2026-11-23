# Current Weekly Group Assignment

`CURRENT_GROUP` replaces the retired `COMPETITION_GROUP` and `GROUP_MEMBER` tables.

```mermaid
flowchart TD
    A[Weekly assignment batch] --> B[Load eligible users and accepted friendships]
    B --> C[Prefer friend relationships]
    C --> D[Use last_group_id to reduce repeats]
    D --> E[Write CURRENT_GROUP rows as one batch]
```

## Tables / columns used

- `CURRENT_GROUP`: `group_id`, `user_id`, `last_group_id`, `week_start_at`
- `FRIENDSHIP`: requester, receiver, status

## Rules

- Run once weekly; all rows in a batch share `week_start_at`.
- Eligible users are those who have saved a profile (`name` is set). If this week's batch already exists, a second run changes nothing.
- Accepted friendships receive higher grouping weight; `last_group_id` reduces repeats.
- The intended rule is one group per user per batch. `(group_id, user_id)` alone does not enforce it; add a unique constraint if database enforcement is required.

## User Flow

### Scenario 1 — User opens Competition before weekly assignment is ready

1. User opens **Competition**.
2. If the weekly assignment is not available yet, show:

**Preparing this week's group**

`We're matching you with other users for this week's competition.`

3. Disable ranking interactions until assignment is complete.
4. No manual group selection is required.

---

### Weekly backend assignment

1. At the beginning of each competition week:
   - collect eligible users
   - read friendship relationships
   - read previous/current grouping information
2. Friends receive a higher probability of being assigned together.
3. Previously repeated group combinations receive lower priority.
4. Remaining group spaces are randomly filled.
5. Complete the assignment for all users.
6. Batch update CURRENT_GROUP.
7. All rows use the same week_start_at.

---

### Scenario 2 — Assignment completed

1. User opens Competition.
2. Show:

**This Week's Group**

Display group members as cards:
- Name
- Level
- Weekly XP

3. Highlight current user.

Example:

`Group 12`
`Week of Sep 7`

- Alex — Level 6
- You — Level 4
- Sam — Level 5
- Chris — Level 3

4. Show a short explanation:

`Friends may be grouped together. Remaining spaces are matched automatically.`

5. User cannot manually move or change group.
6. Competition remains active until the next weekly assignment.