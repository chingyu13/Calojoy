# Edit / Delete and XP Recalculation

```mermaid
flowchart TD
    A[User edits or deletes a food/activity log] --> B{Within allowed window?}
    B -->|No| X[Reject]
    B -->|Yes| C[Update or soft-delete the log]
    C --> D{Record type}
    D -->|Food| E[Re-evaluate nutrition balance]
    D -->|Activity| F[Recalculate configured activity XP]
    E --> G[Adjust XP_TRANSACTION if required]
    F --> G
```

## Rules

- Use `deleted_at` for soft deletion and auditability. A soft-deleted log can still be read but not edited (`PUT` answers 404 `This record has been deleted.`).
- Recalculate from the current valid state; do not award an independent second reward for an edit.
- The exact XP adjustment/reversal strategy follows the nutrition-bonus and configured-activity scoring rules in this folder.


## User Flow

### Scenario 1 — Edit an existing record

1. User opens **History**.
2. Show Food and Activity records ordered by date/time.
3. User selects a record.
4. Open **Record Details**.
5. Show:
   - record information
   - Edit button
   - Delete button
6. User clicks **Edit**.
7. Open the same editable form used when the record was created.
8. Pre-fill existing values.
9. User modifies the record.
10. User clicks **Save Changes**.
11. System validates whether editing is still allowed.
12. If outside the allowed edit period:
    - show popup:
      - `This record can no longer be edited.`
    - button: `Close`
13. If valid:
    - update the log
    - recalculate the related XP
    - compare old XP with new XP
    - create an adjustment XP_TRANSACTION

Example:

`Previous XP: 30`
`Updated XP: 20`
`Adjustment: -10 XP`

14. Show confirmation:

**Record Updated**

`Your XP has been adjusted by -10 XP.`

15. Return to Record Details or History.

---

### Scenario 2 — Delete record

1. User opens a Food or Activity record.
2. User clicks **Delete**.
3. Show confirmation modal:

**Delete this record?**

`This will remove the record from your active history and may change your XP.`

Buttons:
- `Cancel`
- `Delete`

4. If user confirms:
   - soft-delete the record using deleted_at
   - recalculate affected XP
   - create an XP adjustment transaction if necessary
5. Show:

**Record Deleted**

`XP adjustment: -20 XP`

6. Return to History.