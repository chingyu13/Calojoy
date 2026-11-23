import type { Activity, ActivityReference, Meal, MealItem, StreakChallenge, TargetValues, XpTransaction } from '../types'
import { fallbackActivities } from './referenceFallbacks'

export const round = (n: number) => Math.round((n + Number.EPSILON) * 100) / 100
/** "+8 XP", "-10 XP", "0 XP". */
export const signedXp = (n: number) => `${n > 0 ? '+' : ''}${round(n)} XP`
export const dateKey = (value: string | Date = new Date()) => {
  const d = new Date(value)
  return `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, '0')}-${String(d.getDate()).padStart(2, '0')}`
}
export const localInput = (value: string | Date = new Date()) => {
  const d = new Date(value)
  return `${dateKey(d)}T${String(d.getHours()).padStart(2, '0')}:${String(d.getMinutes()).padStart(2, '0')}`
}
export function shiftDay(day: string, delta: number) {
  const d = new Date(`${day}T12:00:00`); d.setDate(d.getDate() + delta); return dateKey(d)
}
export function weekStart(value = new Date()) {
  return shiftDay(dateKey(value), -((value.getDay() + 6) % 7))
}
export function eventError(eventAt: string | undefined, now = new Date()) {
  const t = new Date(eventAt ?? '').getTime()
  if (!Number.isFinite(t)) return 'Choose when this happened.'
  if (t > now.getTime()) return 'The time cannot be in the future.'
  if (now.getTime() - t > 48 * 3600000) return 'Logs can only be added or changed within 48 hours of the event.'
  return ''
}
export const mealLabel = (eventAt: string) => {
  const hour = new Date(eventAt).getHours()
  return hour >= 5 && hour < 11 ? 'Breakfast' : hour >= 11 && hour < 15 ? 'Lunch' : hour >= 17 && hour < 21 ? 'Dinner' : 'Snack'
}
export const eventOf = (log: { eventAt?: string; createdAt?: string }) => log.eventAt ?? log.createdAt ?? ''
export const titleCase = (s: string) => s.replaceAll('_', ' ').replace(/\b\w/g, l => l.toUpperCase())
export const activityReferences: ActivityReference[] = [...fallbackActivities]
export function replaceActivityReferences(next: ActivityReference[]) {
  if (next.length) activityReferences.splice(0, activityReferences.length, ...next)
}
// Approximate MET values from the Compendium of Physical Activities, one per
// activity in the reference catalogue. Anything missing falls back to 5.
const ACTIVITY_MET: Record<string, number> = {
  badminton: 5.5, baseball: 5, basketball: 6.5, boxing: 9, canoeing: 4, cycling: 7.5,
  dancing: 5, elliptical: 5, football: 7, golf: 4.8, hiking: 6, jogging: 7, jump_rope: 11,
  kayaking: 5, martial_arts: 10, pickleball: 4.5, pilates: 3, plank: 3.8, push_ups: 8, rock_climbing: 8,
  rowing: 7, running: 9.8, sit_ups: 8, skiing: 7, snowboarding: 5.3, squats: 5,
  stair_climbing: 8.8, surfing: 3, swimming: 7, table_tennis: 4, tennis: 7.3, treadmill: 7,
  volleyball: 4, walking: 3.5, weight_training: 5, yoga: 2.5,
}

/** Minutes of exercise: the timer's duration if there is one, else whichever detail is timed. */
function activityMinutes(activity: Partial<Activity>, ref?: ActivityReference): number {
  if (activity.duration && activity.duration > 0) return activity.duration
  if (ref?.detail1Unit === 'minutes') return activity.detail1Value ?? 0
  if (ref?.detail1Unit === 'seconds') return (activity.detail1Value ?? 0) / 60
  if (ref?.detail2Unit === 'minutes') return activity.detail2Value ?? 0
  return 0
}

/**
 * kcal ≈ MET × body weight (kg) × hours. Only used when the user left
 * calories blank; undefined when there is no duration to estimate from.
 */
export function estimateCaloriesBurned(activity: Partial<Activity>, weightKg: number): number | undefined {
  const ref = activityReferences.find(r => r.id === activity.activityId)
  const minutes = activityMinutes(activity, ref)
  const kcal = Math.round((ACTIVITY_MET[activity.activityId ?? ''] ?? 5) * weightKg * minutes / 60)
  return kcal > 0 ? kcal : undefined
}

/** Recorded calories if the user entered them, otherwise the estimate (0 if neither). */
export const caloriesFor = (activity: Partial<Activity>, weightKg: number) =>
  activity.caloriesBurned ?? estimateCaloriesBurned(activity, weightKg) ?? 0

export function activityScore(activity: Partial<Activity>) {
  const r = activityReferences.find(r => r.id === activity.activityId)
  if (!r || !Number.isFinite(activity.detail1Value) || Number(activity.detail1Value) <= 0) return 0
  return round(Math.min(Number(activity.detail1Value) * r.detail1Rate, r.detail1Cap) + Math.min((activity.detail2Value ?? 0) * r.detail2Rate, r.detail2Cap))
}
export function validateActivity(a: Partial<Activity>, others: Activity[], editId?: string) {
  const error = eventError(a.eventAt)
  if (error) throw new Error(error)
  const r = activityReferences.find(r => r.id === a.activityId)
  if (!r) throw new Error('Choose a supported activity.')
  if (!Number.isFinite(a.detail1Value) || Number(a.detail1Value) <= 0 || Number(a.detail1Value) > 999999.99) throw new Error(`Enter a valid ${r.detail1Name.toLowerCase()}.`)
  if (a.detail2Value != null && (!Number.isFinite(a.detail2Value) || a.detail2Value < 0 || a.detail2Value > 999999.99)) throw new Error('The optional detail must be zero or greater.')
  if (a.caloriesBurned != null && (!Number.isFinite(a.caloriesBurned) || a.caloriesBurned <= 0 || a.caloriesBurned > 50000)) throw new Error('Calories burned must be above 0 and at most 50,000.')
  if (others.some(o => !o.deletedAt && o.id !== editId && o.activityId === a.activityId && new Date(eventOf(o)).getTime() === new Date(a.eventAt!).getTime())) throw new Error('This activity is already logged at that time. Edit the existing entry instead.')
}
/** The same food at a new weight: kcal and macros follow the grams. */
export function rescaleItem(item: MealItem, weightG: number): MealItem {
  const from = Number(item.weightG)
  const moved = { ...item, weightG, quantity: `${weightG} g` }
  if (!Number.isFinite(from) || from <= 0) return moved
  const k = weightG / from
  const scale = (v: number | undefined) => (v == null ? v : round(v * k))
  return { ...moved, calories: round(item.calories * k), proteinG: scale(item.proteinG), carbsG: scale(item.carbsG), fatG: scale(item.fatG) }
}
/** A new or unmatched item with no numbers yet; a confirmed 0 kcal item (water) has its macros. */
export function needsNutrition(item: MealItem): boolean {
  return !item.calories && item.proteinG == null && item.carbsG == null && item.fatG == null
}

/**
 * The serving that gram changes scale from. The remembered one stays while it still
 * explains the item (e.g. the grams were only cleared); a re-estimate, another food
 * or a typed kcal makes the item itself the new base.
 */
export function nutritionBase(base: MealItem | undefined, item: MealItem): MealItem | undefined {
  if (!item.weightG || needsNutrition(item)) return base
  if (base) {
    const scaled = rescaleItem(base, item.weightG)
    const same = (a?: number, b?: number) => (a == null && b == null) || (a != null && b != null && Math.abs(a - b) < 0.011)
    if (same(scaled.calories, item.calories) && same(scaled.proteinG, item.proteinG) && same(scaled.carbsG, item.carbsG) && same(scaled.fatG, item.fatG)) return base
  }
  return item
}
export function validateFood(items: MealItem[]) {
  if (!items.length) throw new Error('Add at least one food item.')
  for (const i of items) {
    if (!i.name.trim() || i.name.length > 150) throw new Error('Each food needs a name of 1–150 characters.')
    if (!Number.isFinite(i.weightG) || Number(i.weightG) <= 0 || Number(i.weightG) > 20000) {
      throw new Error(`Enter a portion weight for ${i.name || 'each food'}.`)
    }
    if (!Number.isFinite(i.calories) || Number(i.calories) < 0 || Number(i.calories) > 20000) {
      throw new Error(`Enter calories for ${i.name || 'each food'}.`)
    }
    for (const [key, max] of [['proteinG', 5000], ['carbsG', 5000], ['fatG', 5000]] as const) {
      // The backend stores all three, so a blank must not quietly become 0 g.
      if (i[key] == null) throw new Error(`Add the nutrition values (protein, carbs and fat) for ${i.name}. Use 0 if there is none.`)
      if (!Number.isFinite(i[key]) || Number(i[key]) < 0 || Number(i[key]) > max) {
        throw new Error(`Check the nutrition values for ${i.name}.`)
      }
    }
  }
}
export function nutritionBalance(meals: Meal[], day: string, targets: TargetValues | null) {
  const items = meals.filter(m => !m.deletedAt && eventOf(m) && dateKey(eventOf(m)) === day).flatMap(m => m.items)
  const sum = (key: 'calories' | 'proteinG' | 'carbsG' | 'fatG') => round(items.reduce((n, i) => n + (i[key] ?? 0), 0))
  const metrics = [
    { label: 'Calories', value: sum('calories'), target: targets?.dailyIntakeKcal ?? 0, high: 1.1, reward: 5, unit: 'kcal', known: true },
    { label: 'Protein', value: sum('proteinG'), target: targets?.proteinG ?? 0, high: 1.4, reward: 2, unit: 'g', known: items.every(i => i.proteinG != null) },
    { label: 'Carbohydrates', value: sum('carbsG'), target: targets?.carbsG ?? 0, high: 1.2, reward: 2, unit: 'g', known: items.every(i => i.carbsG != null) },
    { label: 'Fat', value: sum('fatG'), target: targets?.fatG ?? 0, high: 1.2, reward: 2, unit: 'g', known: items.every(i => i.fatG != null) },
  ].map(m => ({ ...m, inBand: m.known && m.target > 0 && m.value >= round(m.target * .8) && m.value <= round(m.target * m.high), percent: m.target ? m.value / m.target : 0 }))
  const lowest = [...metrics.slice(1)].sort((a, b) => a.percent - b.percent)[0]
  const suggestion = metrics.every(m => m.inBand) ? 'All four measures are in range today.' : !metrics.every(m => m.known) ? 'Add the missing macros in older entries to see your complete nutrition balance.' : lowest.percent < .8 ? ({ Protein: 'For your next meal, consider a source of lean protein.', Carbohydrates: 'For your next meal, consider whole grains or fruit.', Fat: 'For your next meal, consider nuts, seeds, or avocado.' }[lowest.label] ?? '') : 'Some totals are above their target range. Review your portions and aim for balance across the day.'
  return { metrics, points: metrics.reduce((n, m) => n + (m.inBand ? m.reward : 0), 0), suggestion }
}
/** The nutrition XP the backend awarded for `day` (its single NUTRITION_BONUS row). */
export const nutritionXp = (ledger: XpTransaction[], day: string) =>
  round(ledger.filter(t => t.eventDate === day && t.sourceType === 'NUTRITION_BONUS').reduce((n, t) => n + t.points, 0))
export const challengeReward = (target: 10 | 25 | 50) => ({ 10: 15, 25: 40, 50: 100 })[target]
export function challengeProgress(c: StreakChallenge) {
  let count = 0
  while (count < c.target && c.activeDates.includes(shiftDay(c.startedAt, count))) count++
  return count
}
/**
 * XP each activity on `day` earns, mirroring `XpService.updateActivityXp`:
 * earliest event first, until the day reaches the 60 XP cap. The backend
 * writes the real rows; this only previews them before saving.
 */
export function activityXpForDay(activities: Activity[], day: string) {
  const logs = activities
    .filter(a => !a.deletedAt && eventOf(a) && dateKey(eventOf(a)) === day)
    .sort((a, b) => eventOf(a).localeCompare(eventOf(b)))

  const points = new Map<string, number>()
  let dayTotal = 0

  for (const log of logs) {
    const earned = round(Math.min(activityScore(log), 60 - dayTotal))
    points.set(log.id, earned)
    dayTotal = round(dayTotal + earned)
  }

  return { points, dayTotal }
}
export const lifetimeXp = (ledger: XpTransaction[]) => round(ledger.reduce((n, t) => n + t.points, 0))
// Mirrors XpService.getLevel, only to draw the progress bar between levels.
export const XP_PER_LEVEL = 250
export const weeklyXp = (ledger: XpTransaction[], start: string) => round(ledger.filter(t => t.eventDate >= start && t.eventDate < shiftDay(start, 7) && t.sourceType !== 'STREAK_CHALLENGE_BONUS').reduce((n, t) => n + t.points, 0))
export function competitionRanks<T extends { points: number }>(members: T[]) {
  const sorted = [...members].sort((a, b) => b.points - a.points)
  return sorted.map((member, i) => ({ ...member, rank: sorted.findIndex(m => m.points === sorted[i].points) + 1 }))
}
