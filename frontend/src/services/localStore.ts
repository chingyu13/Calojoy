/**
 * Browser-side cache, scoped per account so signing in as someone else never
 * shows the previous user's data.
 *
 * Logs, XP, challenges and target history come from the backend; they are
 * cached here so a reload or a dead backend still shows the last known state.
 * Drafts only live here.
 */
import type { Activity, AuthUser, Meal, MealItem, Profile, XpTransaction, StreakChallenge, TargetSnapshot } from '../types'

const SESSION_KEY = 'calojoy-session-v2'
const USER_DATA_PREFIX = 'calojoy-user-v2:'

export type UserData = {
  meals: Meal[]
  activities: Activity[]
  draftMeal: MealItem[]
  draftActivity: Partial<Activity>
  ledger: XpTransaction[]
  level?: number
  challenges: StreakChallenge[]
  targetHistory: TargetSnapshot[]
  draftMealEventAt: string
  editingMealId?: string
  editingActivityId?: string
}

export type CachedSession = {
  user: AuthUser
  profile: Profile | null
}

const EMPTY_USER_DATA: UserData = { meals: [], activities: [], draftMeal: [], draftActivity: {}, ledger: [], challenges: [], targetHistory: [], draftMealEventAt: '' }

function read<T>(key: string): T | null {
  try {
    const raw = localStorage.getItem(key)
    return raw ? (JSON.parse(raw) as T) : null
  } catch {
    return null
  }
}

function write(key: string, value: unknown) {
  try {
    localStorage.setItem(key, JSON.stringify(value))
  } catch {
    // Private browsing or a full quota — the backend stays the source of truth.
  }
}

export function readUserData(email: string): UserData {
  const stored = read<Partial<UserData>>(`${USER_DATA_PREFIX}${email}`)
  if (stored) {
    return {
      meals: stored.meals || [],
      activities: stored.activities || [],
      draftMeal: stored.draftMeal || [],
      draftActivity: stored.draftActivity || {},
      ledger: stored.ledger || [],
      level: stored.level,
      challenges: stored.challenges || [],
      targetHistory: stored.targetHistory || [],
      draftMealEventAt: stored.draftMealEventAt || '',
      editingMealId: stored.editingMealId,
      editingActivityId: stored.editingActivityId,
    }
  }
  return EMPTY_USER_DATA
}

export function writeUserData(email: string, data: UserData) {
  write(`${USER_DATA_PREFIX}${email}`, data)
}

/** Lets the app paint a signed-in shell instantly while the session is re-checked. */
export function readCachedSession(): CachedSession | null {
  const cached = read<CachedSession>(SESSION_KEY)
  return cached?.user?.email ? cached : null
}

export function writeCachedSession(session: CachedSession) {
  write(SESSION_KEY, session)
}

export function clearCachedSession() {
  try {
    localStorage.removeItem(SESSION_KEY)
  } catch {
    // Nothing to clean up.
  }
}
