# Weekly Ranking

The latest schema identifies a weekly group's members with `CURRENT_GROUP` and aggregates XP from `XP_TRANSACTION`; it has no active-day table.

```mermaid
flowchart TD
    A[User opens ranking] --> B[Find CURRENT_GROUP rows for the week]
    B --> C[Load group members]
    C --> D[Sum XP_TRANSACTION.points by user and event_date]
    D --> E[Return ranking]
```

## Tables / columns used

- `CURRENT_GROUP`: `group_id`, `user_id`, `week_start_at`
- `XP_TRANSACTION`: `user_id`, `points`, `event_date`

## Ranking rule

- Rank by weekly XP descending, where weekly XP is `SUM(points)` for `event_date` in that group's competition week and `source_type` is not `STREAK_CHALLENGE_BONUS`.
- Use **competition ranking**: tied users share a rank and the next rank skips positions. For scores `25, 25, 21, 20, 10`, ranks are `1, 1, 3, 4, 5`.
- There is no active-day tie-break and no ranking reward in the current MVP. Food, activity, and nutrition-balance XP count; challenge-completion XP does not.

## User Flow

The **Ranking** tab has two views and nothing else: **Weekly ranking** and **My XP** (level progress, streak-challenge progress and history, link to XP history). It opens on Weekly ranking when the user is in this week's group, and on My XP when they are not assigned yet. The user can switch views at any time.

### Scenario 1 — User opens Competition before weekly assignment is ready

1. User opens **Ranking**; it opens on **My XP**.
2. If the user switches to Weekly ranking before the assignment is available, show:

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

1. User opens Ranking; it opens on **Weekly ranking**.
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