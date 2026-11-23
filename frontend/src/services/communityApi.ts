/** Friends and weekly groups against `FriendshipController`, `UserController` and `CompetitionController`. */
import { apiJson, apiUrl, postJson } from './apiClient'
export type Person = { userId: number; name: string; avatar?: string | null }
export type Friendship = { id: string; requester: Person; receiver: Person; status: 'PENDING' | 'ACCEPTED' | 'REJECTED' }
/** An accepted friend's recent activity (`GET /friendships/activity`). */
export type FriendActivity = { activityLogId: number; friend: Person; activityName: string; detail1Value: number; detail1Unit: string; caloriesBurned: number | null; eventAt: string; createdAt: string }
/** An admin quest: do `action` before `expiresAt` for `points` XP. */
export type Quest = { id: number; action: 'OPEN_APP' | 'WALK_30_MIN'; points: number; expiresAt: string }
/** A food or activity invite between friends (`InvitationController`). Dates are YYYY-MM-DD. */
export type Invitation = {
  id: number
  type: 'FOOD' | 'ACTIVITY'
  title: string
  planDate: string
  status: 'INVITED' | 'ACCEPTED' | 'REJECTED' | 'COMPLETED'
  requester: Person
  receiver: Person
  notes: { invite: string | null; reply: string | null; complete: string | null }
  completedBy: number | null
  activity: { activityName: string; detail1Value: number; detail1Unit: string; detail2Value: number | null; detail2Unit: string | null; caloriesBurned: number | null; eventAt: string } | null
  hasPhoto: boolean
  createdAt: string
  repliedAt: string | null
  completedAt: string | null
}
export type NewInvitation = { receiverId: number; type: Invitation['type']; title: string; planDate: string; note: string }
export type WeeklyGroup = { groupId: number; weekStartAt: string; members: { userId: number; name: string; level: number; points: number; avatar?: string | null }[] }
export const communityApi = {
  friendships: () => apiJson<Friendship[]>('/friendships'),
  friendActivity: () => apiJson<FriendActivity[]>('/friendships/activity'),
  quests: () => apiJson<Quest[]>('/quests'),
  claimQuest: (id: number) => postJson(`/quests/${id}/claim`, {}),
  search: (query: string) => apiJson<Person[]>(`/user/search?query=${encodeURIComponent(query)}`),
  request: (receiverId: number) => postJson('/friendships', { receiverId }),
  respond: (id: string, status: 'ACCEPTED' | 'REJECTED') => postJson(`/friendships/${encodeURIComponent(id)}/response`, { status }),
  group: () => apiJson<WeeklyGroup>('/competition/current'),
  invitations: () => apiJson<Invitation[]>('/invitations'),
  invite: (body: NewInvitation) => postJson<Invitation>('/invitations', body),
  replyInvite: (id: number, status: 'ACCEPTED' | 'REJECTED', note: string) => postJson<Invitation>(`/invitations/${id}/reply`, { status, note }),
  /** Multipart: optional `note`, `activityLogId` and `photo`. */
  completeInvite: (id: number, form: FormData) => apiJson<Invitation>(`/invitations/${id}/complete`, { method: 'POST', body: form }),
  invitePhotoUrl: (id: number) => apiUrl(`/invitations/${id}/photo`),
}
