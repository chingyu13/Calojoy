/** Admin panel against `AdminController` (admin role only). */
import { apiJson, postJson } from './apiClient'

export type AdminStats = {
  users: number
  usersWithProfile: number
  activeUsers: number
  activeGroups: number
  friendships: Record<string, number>
  activityLogsToday: number
  activityLogsLast7Days: number
  foodLogsToday: number
  foodLogsLast7Days: number
}

export type SentQuest = {
  id: number
  action: 'OPEN_APP' | 'WALK_30_MIN'
  points: number
  createdAt: string
  expiresAt: string
  sent: number
  completed: number
}

export const adminApi = {
  stats: () => apiJson<AdminStats>('/admin/stats'),
  regroup: () => postJson<AdminStats>('/admin/regroup', {}),
  quests: () => apiJson<SentQuest[]>('/admin/quests'),
  sendQuest: (quest: { action: SentQuest['action']; points: number; minutes: number; targetSql: string }) =>
    postJson<SentQuest>('/admin/quests', quest),
}

export const QUEST_LABELS: Record<SentQuest['action'], string> = {
  OPEN_APP: 'Open the app',
  WALK_30_MIN: 'Walk for 30 minutes',
}
