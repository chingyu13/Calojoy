export type MealItem = {
  id: string
  name: string
  quantity: string
  calories: number
  weightG?: number
  proteinG?: number
  carbsG?: number
  fatG?: number
  foodId?: number
  nutritionSource?: 'DB' | 'AI' | 'Manual' | 'ExternalAPI' | 'Others'
}

export type Meal = {
  id: string
  /** Legacy UI fields; new food logs derive labels from eventAt and XP from the ledger. */
  type?: string
  time?: string
  items: MealItem[]
  xp?: number
  createdAt?: string
  eventAt?: string
  updatedAt?: string
  deletedAt?: string
}

export type Activity = {
  id: string
  type: string
  activityId?: string
  detail1Value?: number
  detail2Value?: number
  caloriesBurned?: number
  startTime: string
  duration: number
  distance?: string
  intensity?: string
  sets?: number
  note?: string
  xp: number
  createdAt?: string
  eventAt?: string
  updatedAt?: string
  deletedAt?: string
}

/** Matches the backend `Gender` enum. */
export type Gender = 'MALE' | 'FEMALE'

/** Matches the backend `NutritionGoal` enum. */
export type NutritionGoal = 'INCREASE_MUSCLE' | 'LOSE_WEIGHT' | 'GAIN_WEIGHT' | 'NUTRITION_BALANCE'

/** The profile fields of the backend `User` (ProfileResponse), plus the account email. */
export type Profile = {
  name: string
  /** Optional handle, distinct from email. Blank means the backend falls back to email. */
  username?: string
  email: string
  birthday: string
  /** Empty until the user picks a biological sex on the profile form. */
  gender: Gender | ''
  height: number
  weight: number
  goal: NutritionGoal
  mobile?: string
  location?: string
  cityId?: number
  country?: string
  timezone?: string
  /** The target the backend calculated on the last profile save; XP is scored against it. */
  nutritionTarget?: ServerNutritionTarget
  /** Creature profile picture, "expression:tone:x,y"; missing means the default face. */
  avatar?: string
}

/** The target numbers the backend stores; age and BMR are only worked out locally. */
export type TargetValues = Pick<NutritionTargets, 'dailyIntakeKcal' | 'weeklyActivityKcal' | 'proteinG' | 'carbsG' | 'fatG'>

export type ServerNutritionTarget = TargetValues & {
  calculatedAt: string
}

export type AuthUser = {
  id: number
  email: string
  username: string
  admin?: boolean
}

/**
 * Daily targets. The backend's USER_NUTRITION_TARGET values win when present;
 * age and BMR are only ever computed here (see targetsFor in AppStore).
 */
export type NutritionTargets = {
  age: number
  bmr: number
  dailyIntakeKcal: number
  weeklyActivityKcal: number
  proteinG: number
  carbsG: number
  fatG: number
}

export type DailyGoals = {
  calories: number
  protein: number
  carbs: number
  fat: number
  steps: number
  activeMinutes: number
  xp: number
}

export type AppState = {
  /** `loading` until the session check against the backend finishes. */
  status: 'loading' | 'ready'
  authenticated: boolean
  onboarded: boolean
  user: AuthUser | null
  profile: Profile
  targets: NutritionTargets | null
  goals: DailyGoals
  meals: Meal[]
  activities: Activity[]
  draftMeal: MealItem[]
  draftActivity: Partial<Activity>
  /** Set when the backend is unreachable and the UI is running on cached data. */
  syncError: string
  ledger: XpTransaction[]
  /** From `GET /xp/level`; the backend owns the level rule. */
  level: number
  /** True once `level` has been read from the backend this session (not just the device cache). */
  levelSynced?: boolean
  challenges: StreakChallenge[]
  targetHistory: TargetSnapshot[]
  draftMealEventAt: string
  editingMealId?: string
  editingActivityId?: string
}

export type XpTransaction = { id: string; sourceType: 'FOOD' | 'FOOD_EDIT' | 'ACTIVITY' | 'ACTIVITY_EDIT' | 'NUTRITION_BONUS' | 'SUGGESTION_BONUS' | 'STREAK_CHALLENGE_BONUS'; sourceLogId: string | null; points: number; eventDate: string; createdAt: string }
export type TargetSnapshot = { calculatedAt: string; targets: TargetValues }
export type StreakChallenge = { id: string; startedAt: string; target: 10 | 25 | 50; status: 'ongoing' | 'completed' | 'failed'; activeDates: string[]; completeAt?: string }
export type ActivityReference = { id: string; serverId?: number; name: string; detail1Name: string; detail1Unit: string; detail1Rate: number; detail1Cap: number; detail2Name: string; detail2Unit: string; detail2Rate: number; detail2Cap: number }
export type LocationOption = { cityId: number; country: string; city: string; timezone: string }
export type FoodReferenceOption = { id: number; name: string; kcalPer100g: number; proteinGPer100g: number; carbsGPer100g: number; fatGPer100g: number; source: string }
