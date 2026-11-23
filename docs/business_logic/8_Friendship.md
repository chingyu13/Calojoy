# Friendship

```mermaid
flowchart TD
    A[User sends request] --> B{Requester equals receiver?}
    B -->|Yes| X[Reject]
    B -->|No| C{Active relationship exists?}
    C -->|Yes| Y[Reject duplicate]
    C -->|No| D[Create PENDING FRIENDSHIP]
    D --> E[Receiver responds]
    E -->|Accept| F[Set ACCEPTED and status_update_at]
    E -->|Reject| G[Set REJECTED and status_update_at]
```

## Rules

- Accepted friends see each other's activity logs from the last 7 days in the Notifications feed (`GET /friendships/activity`). Pending, rejected and non-friends see nothing.

- Requester and receiver differ.
- Only one active relationship/request exists for a pair in either direction.
- Accepted friendships can receive a higher current-grouping weight.

## User Flow

### Scenario 1 — Find and add a friend

1. On **Profile**, the **Friends** card shows a horizontal row of friend avatars (and a count of pending invites). User taps it.
2. The **Friends** page shows three tabs:
   - `Friends` — accepted friendships
   - `Requested` — requests the user sent that are still pending
   - `Invited` — requests other users sent to the user, with Accept / Decline
   and an **Add friends** search section below.
3. User searches by supported identifier, e.g. name/email.
4. Display matching users as cards.
5. Each result shows:
   - avatar and display name
   - Add Friend button, or the existing status (`Friends`, `Requested`, `Invited you`)
6. User clicks **Add Friend**.

### Normal request

7. If there is no existing relationship:
   - create FRIENDSHIP with status `PENDING`
8. Button changes to:
    - `Requested`

Show toast:
`Friend request sent.`

---

### Reverse pending request

If User A sends User B a request while User B already has a pending request to User A:

1. Backend detects the reverse pending request.
2. Relationship automatically becomes `ACCEPTED`.
3. Show:

**You're now friends!**

4. Both users appear in each other's friend lists.

---

### Scenario 2 — Receive friend request

1. User opens the **Invited** tab on the Friends page, or the **Notifications** page (incoming invites are listed there too).
2. Each incoming request is shown as a card.
3. Each card has:
   - `Accept`
   - `Reject`

4. User clicks **Accept**:
   - status → ACCEPTED
   - move user into Friends list

5. User clicks **Reject**:
   - status → REJECTED
   - remove request from active pending list

---

### Empty states

No friends:
`You haven't added any friends yet.`

No requests:
`No pending friend requests.`