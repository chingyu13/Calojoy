import {
  createContext,
  type ReactNode,
  useCallback,
  useContext,
  useEffect,
  useMemo,
  useRef,
  useState,
} from 'react'
import type {
  Activity,
  AppState,
  AuthUser,
  DailyGoals,
  Meal,
  MealItem,
  NutritionTargets,
  Profile,
  XpTransaction,
} from '../types'
import { ApiError } from '../services/apiClient'
import { fetchActivityReferences } from '../services/referenceApi'
import { fetchCurrentUser, login, logout, registerAccount } from '../services/authApi'
import { EMPTY_PROFILE, fetchNutritionTargets, fetchProfile, saveAvatar as saveAvatarRequest, saveProfile as saveProfileRequest } from '../services/profileApi'
import {
  createActivityLog,
  createFoodLog,
  deleteActivityLog,
  deleteFoodLog,
  fetchActivityLogs,
  fetchFoodLogs,
  isServerLogId,
  updateActivityLog,
  updateFoodLog,
} from '../services/logApi'
import { fetchXpLevel, fetchXpTransactions } from '../services/xpApi'
import { fetchStreakChallenges, startStreakChallenge } from '../services/streakApi'
import { activityReferences, replaceActivityReferences, dateKey, estimateCaloriesBurned, eventError, eventOf, lifetimeXp, round, validateActivity, validateFood } from '../services/businessRules'
import { calculateTargets } from '../services/nutrition'
import {
  clearCachedSession,
  readCachedSession,
  readUserData,
  writeCachedSession,
  writeUserData,
} from '../services/localStore'

/** Used before a profile exists, and for goals the nutrition target does not cover. */
const FALLBACK_GOALS: DailyGoals = {
  calories: 2000,
  protein: 110,
  carbs: 250,
  fat: 67,
  steps: 6000,
  activeMinutes: 30,
  xp: 50,
}

type InternalState = Omit<AppState, 'goals'>

const signedOutState = (): InternalState => ({
  status: 'ready',
  authenticated: false,
  onboarded: false,
  user: null,
  profile: EMPTY_PROFILE,
  targets: null,
  meals: [],
  activities: [],
  draftMeal: [],
  draftActivity: {},
  syncError: '',
  ledger: [], level: 1, challenges: [], targetHistory: [], draftMealEventAt: '',
})

/** Calories and macros come from the nutrition target; the rest are fixed defaults. */
function deriveGoals(targets: NutritionTargets | null): DailyGoals {
  if (!targets) return FALLBACK_GOALS
  return {
    ...FALLBACK_GOALS,
    calories: targets.dailyIntakeKcal,
    protein: Math.round(targets.proteinG),
    carbs: Math.round(targets.carbsG),
    fat: Math.round(targets.fatG),
  }
}

/**
 * The backend scores nutrition XP against the target it stored on the last
 * profile save, so its numbers win. Age and BMR only exist locally.
 */
function targetsFor(profile: Profile | null): NutritionTargets | null {
  const computed = calculateTargets(profile)
  const server = profile?.nutritionTarget
  if (!computed || !server) {
    return computed
  }

  const { calculatedAt: _calculatedAt, ...serverTargets } = server
  return { ...computed, ...serverTargets }
}

function blankProfile(email: string): Profile {
  return { ...EMPTY_PROFILE, email, name: email.split('@')[0] || 'New user' }
}

/** A signed-in state built from an account plus whatever this device has cached for it. */
function sessionState(
  user: AuthUser,
  profile: Profile | null,
  extra: Partial<InternalState> = {},
): InternalState {
  const data = readUserData(user.email)
  return {
    status: 'ready',
    authenticated: true,
    onboarded: Boolean(profile),
    user,
    profile: profile ?? blankProfile(user.email),
    targets: targetsFor(profile),
    meals: data.meals,
    activities: data.activities,
    draftMeal: data.draftMeal,
    draftActivity: data.draftActivity,
    syncError: '',
    // Cached copies until `refresh` reads them from the backend.
    ledger: data.ledger,
    level: data.level ?? 1,
    challenges: data.challenges,
    targetHistory: data.targetHistory,
    draftMealEventAt: data.draftMealEventAt,
    editingMealId: data.editingMealId,
    editingActivityId: data.editingActivityId,
    ...extra,
  }
}

/** A saved log plus the XP the backend added or removed for it; null if XP could not be re-read. */
export type SavedLog<T> = { log: T; xpChange: number | null }

type AppStore = {
  state: AppState
  /** Resolves with where to send the user next. Rejects with an `ApiError`. */
  signIn: (email: string, password: string, remember?: boolean) => Promise<{ onboarded: boolean }>
  register: (email: string, password: string) => Promise<void>
  signOut: () => Promise<void>
  /** Saves to `PUT /user/profile` and recalculates the nutrition target. */
  saveProfile: (patch: Partial<Profile>) => Promise<Profile>
  /** Saves the creature profile picture; null goes back to the default face. */
  saveAvatar: (avatar: string | null) => Promise<void>
  refresh: () => Promise<void>
  setDraftMeal: (items: MealItem[]) => void
  saveMeal: (type?: string, items?: MealItem[]) => Promise<SavedLog<Meal>>
  setMealEventAt: (value: string) => void
  startMeal: (id?: string) => void
  startActivity: (id?: string) => void
  /** Resolves with the XP change the delete caused (null if XP could not be re-read). */
  deleteLog: (kind: 'food' | 'activity', id: string) => Promise<number | null>
  /** Starts a challenge with `PUT /streak-challenge`. */
  acceptChallenge: (target: 10 | 25 | 50) => Promise<void>
  setDraftActivity: (activity: Partial<Activity>) => void
  saveActivity: () => Promise<SavedLog<Activity>>
}

const StoreContext = createContext<AppStore | null>(null)

export function AppStoreProvider({ children }: { children: ReactNode }) {
  const [internal, setInternal] = useState<InternalState>(() => ({ ...signedOutState(), status: 'loading' }))
  const stateRef = useRef(internal)
  stateRef.current = internal
  const rememberRef = useRef(true)

  const applySession = useCallback((user: AuthUser, profile: Profile | null) => {
    setInternal(sessionState(user, profile))
    if (rememberRef.current) writeCachedSession({ user, profile })
  }, [])

  // XP, streaks and target history are written by the backend whenever a log
  // or the profile changes, so they are re-read after every save instead of
  // being worked out here.
  const syncProgress = useCallback(async (): Promise<XpTransaction[] | null> => {
    try {
      const [ledger, level, challenges, targetHistory] = await Promise.all([
        fetchXpTransactions(),
        fetchXpLevel(),
        fetchStreakChallenges(),
        fetchNutritionTargets(),
      ])
      setInternal((current) => ({ ...current, ledger, level, levelSynced: true, challenges, targetHistory }))
      return ledger
    } catch {
      // Keep the cached XP and challenges if the backend is unreachable.
      return null
    }
  }, [])

  // The XP a save or delete changed: the backend ledger total after it minus before it.
  const xpChangeSince = useCallback(async (before: XpTransaction[]) => {
    const after = await syncProgress()
    return after ? round(lifetimeXp(after) - lifetimeXp(before)) : null
  }, [syncProgress])

  // The signed-in user's logs, XP and challenges, after a reload or a login.
  const loadUserData = useCallback(async () => {
    try {
      // Activity logs store the server's numeric activity id; mapping it back
      // to 'walking' etc. needs the server catalogue (the bundled fallback has
      // no serverIds). Load it first, or reloaded logs get a bogus id and
      // Edit opens the wrong activity.
      try { replaceActivityReferences(await fetchActivityReferences()) } catch { /* keep fallback */ }
      const [meals, activities] = await Promise.all([fetchFoodLogs(), fetchActivityLogs()])
      setInternal((current) => ({ ...current, meals, activities, syncError: '' }))
    } catch {
      // Keep device-cached logs if the log API is unreachable.
    }
    await syncProgress()
  }, [syncProgress])

  const refresh = useCallback(async () => {
    let user: AuthUser | null = null
    try {
      user = await fetchCurrentUser()
      const profile = await fetchProfile(user.email)
      applySession(user, profile)
      await loadUserData()
    } catch (error) {
      // Only a 401/403 proves the session is gone. A dead backend answers 500
      // through the dev proxy and a dropped network throws — neither should
      // bounce someone to /login, so fall back to the cached session and say so.
      const expired = error instanceof ApiError && error.unauthorized
      const message = error instanceof ApiError ? error.message : 'Could not reach the Calojoy server.'
      if (!expired) {
        // Never fall back to another account than the one the backend just confirmed.
        const sameAccount = (other: AuthUser | null | undefined) => Boolean(other && (!user || other.email === user.email))
        const cached = readCachedSession()
        if (cached && sameAccount(cached.user)) {
          setInternal(sessionState(cached.user, cached.profile, { syncError: message }))
          return
        }
        if (sameAccount(stateRef.current.user)) {
          setInternal((current) => ({ ...current, status: 'ready', syncError: message }))
          return
        }
      }
      clearCachedSession()
      setInternal({ ...signedOutState(), syncError: expired ? '' : message })
    }
  }, [applySession, loadUserData])

  useEffect(() => {
    // Paint the signed-in shell immediately, then confirm with the backend.
    const cached = readCachedSession()
    if (cached) setInternal(sessionState(cached.user, cached.profile, { status: 'loading' }))
    void refresh()
  }, [refresh])

  // Cache what the backend returned, scoped to the account, so a reload or a
  // dead backend still paints the last known state.
  useEffect(() => {
    if (!internal.user) return
    writeUserData(internal.user.email, {
      meals: internal.meals,
      activities: internal.activities,
      draftMeal: internal.draftMeal,
      draftActivity: internal.draftActivity,
      ledger: internal.ledger, level: internal.level, challenges: internal.challenges, targetHistory: internal.targetHistory,
      draftMealEventAt: internal.draftMealEventAt, editingMealId: internal.editingMealId, editingActivityId: internal.editingActivityId,
    })
  }, [
    internal.user,
    internal.meals,
    internal.activities,
    internal.draftMeal,
    internal.draftActivity, internal.ledger, internal.level, internal.challenges, internal.targetHistory,
    internal.draftMealEventAt, internal.editingMealId, internal.editingActivityId,
  ])

  function commit(next: InternalState) {
    stateRef.current = next
    setInternal(next)
  }

  // A challenge can fail overnight without any log changing, so re-read it
  // when the date rolls over.
  useEffect(() => {
    let visibleDay = dateKey()
    const timer = window.setInterval(() => {
      if (visibleDay === dateKey()) return
      visibleDay = dateKey()
      if (stateRef.current.user) void syncProgress()
    }, 60000)
    return () => window.clearInterval(timer)
  }, [syncProgress])

  const goals = useMemo(() => deriveGoals(internal.targets), [internal.targets])

  const value = useMemo<AppStore>(() => {
    return {
      state: { ...internal, goals },

      signIn: async (email, password, remember = true) => {
        rememberRef.current = remember
        if (!remember) clearCachedSession()
        const user = await login(email.trim(), password)
        const profile = await fetchProfile(user.email)
        applySession(user, profile)
        // Before Home opens, so the challenge offer sees an ongoing challenge.
        await loadUserData()
        return { onboarded: Boolean(profile) }
      },

      register: async (email, password) => {
        const trimmed = email.trim()
        await registerAccount(trimmed, password)
        // Creating the account does not authenticate it; log in for the session.
        const user = await login(trimmed, password)
        rememberRef.current = true
        applySession(user, null)
      },

      signOut: async () => {
        try {
          await logout()
        } finally {
          clearCachedSession()
          setInternal(signedOutState())
        }
      },

      saveProfile: async (patch) => {
        const current = stateRef.current
        const next: Profile = {
          ...current.profile,
          ...patch,
          email: current.user?.email ?? current.profile.email,
        }
        if (!next.name.trim() || next.name.length > 100) throw new Error('Enter a name of 1–100 characters.')
        if (!next.location?.trim()) throw new Error('Enter your city.')
        if (!['MALE', 'FEMALE'].includes(next.gender) || !calculateTargets(next)) throw new Error('Check your biological sex, date of birth, height and weight.')
        const saved = await saveProfileRequest(next)
        const updated = { ...stateRef.current, profile: saved, onboarded: true, targets: targetsFor(saved), syncError: '' }
        commit(updated)
        // A change to the nutrition inputs adds a row to the target history.
        void syncProgress()
        if (rememberRef.current && current.user) writeCachedSession({ user: current.user, profile: saved })
        return saved
      },

      // Shown at once; put back if the server refuses it.
      saveAvatar: async (avatar) => {
        const current = stateRef.current
        const profile = { ...current.profile, avatar: avatar ?? undefined }
        commit({ ...current, profile })
        try {
          await saveAvatarRequest(avatar)
        } catch (error) {
          commit({ ...stateRef.current, profile: { ...stateRef.current.profile, avatar: current.profile.avatar } })
          throw error
        }
        if (rememberRef.current && current.user) writeCachedSession({ user: current.user, profile })
      },

      refresh,

      setDraftMeal: (items) => setInternal((current) => ({ ...current, draftMeal: items })),

      setMealEventAt: (value) => setInternal(current => ({ ...current, draftMealEventAt: value })),
      startMeal: (id) => {
        const meal = stateRef.current.meals.find(m => m.id === id && !m.deletedAt)
        setInternal(current => ({ ...current, editingMealId: meal?.id, draftMeal: meal ? meal.items.map(i => ({ ...i })) : [], draftMealEventAt: meal ? eventOf(meal) : new Date().toISOString() }))
      },
      startActivity: (id) => {
        const activity = stateRef.current.activities.find(a => a.id === id && !a.deletedAt)
        setInternal(current => ({ ...current, editingActivityId: activity?.id, draftActivity: activity ? { ...activity } : {} }))
      },
      saveMeal: async (_type, items) => {
        const current = stateRef.current
        const mealItems = items || current.draftMeal
        const old = current.meals.find(m => m.id === current.editingMealId)
        if (current.editingMealId && (!old || old.deletedAt)) throw new Error('This entry has been deleted. Return to food history to add a new entry.')
        const eventAt = current.draftMealEventAt
        const error = eventError(eventAt) || (old ? eventError(eventOf(old)) : '')
        if (error) throw new Error(error)
        validateFood(mealItems)
        const now = new Date().toISOString()
        const draft: Meal = { id: old?.id ?? crypto.randomUUID(), items: mealItems, eventAt: new Date(eventAt).toISOString(), createdAt: old?.createdAt ?? now, updatedAt: now }
        const meal = isServerLogId(old?.id)
          ? await updateFoodLog(old!.id, draft)
          : await createFoodLog(draft)
        commit({ ...current, meals: old ? current.meals.map(m => m.id === old.id ? meal : m) : [...current.meals, meal], draftMeal: [], editingMealId: undefined, draftMealEventAt: '' })
        return { log: meal, xpChange: await xpChangeSince(current.ledger) }
      },
      setDraftActivity: (activity) => setInternal(current => ({ ...current, draftActivity: { ...current.draftActivity, ...activity } })),
      saveActivity: async () => {
        const current = stateRef.current
        const draft = current.draftActivity
        const old = current.activities.find(a => a.id === current.editingActivityId)
        if (current.editingActivityId && (!old || old.deletedAt)) throw new Error('This entry has been deleted. Return to activity history to add a new entry.')
        if (old && eventError(eventOf(old))) throw new Error(eventError(eventOf(old)))
        validateActivity(draft, current.activities, old?.id)
        const ref = activityReferences.find(r => r.id === draft.activityId)!
        const now = new Date().toISOString()
        // Blank calories get the MET estimate, so weekly burn and the home chart have data.
        const caloriesBurned = draft.caloriesBurned ?? estimateCaloriesBurned(draft, current.profile.weight)
        const draftActivity: Activity = { ...draft, caloriesBurned, id: old?.id ?? crypto.randomUUID(), type: ref.name, startTime: new Date(draft.eventAt!).toLocaleTimeString(), duration: ref.detail1Unit === 'minutes' ? draft.detail1Value! : ref.detail2Unit === 'minutes' ? draft.detail2Value ?? 0 : 0, xp: 0, eventAt: new Date(draft.eventAt!).toISOString(), createdAt: old?.createdAt ?? now, updatedAt: now }
        const activity = isServerLogId(old?.id)
          ? await updateActivityLog(old!.id, draftActivity)
          : await createActivityLog(draftActivity)
        commit({ ...current, activities: old ? current.activities.map(a => a.id === old.id ? activity : a) : [...current.activities, activity], draftActivity: {}, editingActivityId: undefined })
        return { log: activity, xpChange: await xpChangeSince(current.ledger) }
      },
      deleteLog: async (kind, id) => {
        const current = stateRef.current
        const list = kind === 'food' ? current.meals : current.activities
        const log = list.find(l => l.id === id && !l.deletedAt)
        if (!log) throw new Error('This entry is no longer available.')
        const error = eventError(eventOf(log)); if (error) throw new Error(error)
        if (isServerLogId(id)) {
          if (kind === 'food') await deleteFoodLog(id)
          else await deleteActivityLog(id)
        }
        const deletedAt = new Date().toISOString()
        commit(kind === 'food' ? { ...current, meals: current.meals.map(m => m.id === id ? { ...m, deletedAt, updatedAt: deletedAt } : m) } : { ...current, activities: current.activities.map(a => a.id === id ? { ...a, deletedAt, updatedAt: deletedAt } : a) })
        return xpChangeSince(current.ledger)
      },
      acceptChallenge: async (target) => {
        if (![10, 25, 50].includes(target)) throw new Error('Choose a 10, 25, or 50-day challenge.')

        // The backend answers 409 while one is ongoing; say so before calling it.
        if (stateRef.current.challenges.some(c => c.status === 'ongoing')) {
          throw new Error('Finish your current challenge before starting another.')
        }

        const challenge = await startStreakChallenge(target)
        setInternal(current => ({ ...current, challenges: [...current.challenges, challenge] }))
      },
    }
  }, [internal, goals, applySession, loadUserData, refresh, syncProgress, xpChangeSince])

  return <StoreContext.Provider value={value}>{children}</StoreContext.Provider>
}

export function useAppStore() {
  const context = useContext(StoreContext)
  if (!context) throw new Error('useAppStore must be used inside AppStoreProvider')
  return context
}
