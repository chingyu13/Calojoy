/**
 * USER_NUTRITION_TARGET calculation (docs/business_logic/1_User_Profile__Nutrition_Target.md).
 *
 *   age  = today - date_of_birth
 *   BMR  = 10*weight + 6.25*height - 5*age + (male ? 5 : -161)      [Mifflin-St Jeor]
 *   daily_calorie_intake_kcal  = round(BMR * 1.2 * goal.intake)
 *   weekly_calorie_burned_kcal = round(daily_calorie_intake_kcal * goal.burn * 7)
 *   daily_protein_g            = round(weight_kg * goal.proteinPerKg, 2)
 *   daily_fat_g                = round(daily_calorie_intake_kcal * goal.fat / 9, 2)
 *   daily_carbs_g              = (daily_calorie_intake_kcal - protein*4 - fat*9) / 4
 *
 * Goal factors mirror the backend `NutritionGoal` enum (GOAL_FACTORS below).
 * Recalculate whenever gender, date_of_birth, height_cm, weight_kg or goal changes —
 * the store does this on every profile save.
 */
import type { Gender, NutritionGoal, NutritionTargets, Profile } from '../types'

const BMR_OFFSET: Record<Gender, number> = {
  MALE: 5,
  FEMALE: -161,
}

const GOAL_FACTORS: Record<NutritionGoal, { intake: number; proteinPerKg: number; fat: number; burn: number }> = {
  NUTRITION_BALANCE: { intake: 1.0, proteinPerKg: 0.8, fat: 0.3, burn: 0.1 },
  LOSE_WEIGHT: { intake: 0.85, proteinPerKg: 1.6, fat: 0.25, burn: 0.2 },
  GAIN_WEIGHT: { intake: 1.15, proteinPerKg: 1.2, fat: 0.3, burn: 0.1 },
  INCREASE_MUSCLE: { intake: 1.1, proteinPerKg: 2.0, fat: 0.25, burn: 0.15 },
}

function round2(value: number) {
  return Math.round(value * 100) / 100
}

export function ageFromBirthday(birthday: string, today = new Date()): number | null {
  const born = new Date(`${birthday}T00:00:00`)
  if (Number.isNaN(born.getTime()) || !/^\d{4}-\d{2}-\d{2}$/.test(birthday) || born.getFullYear() !== Number(birthday.slice(0,4)) || born.getMonth()+1 !== Number(birthday.slice(5,7)) || born.getDate() !== Number(birthday.slice(8,10))) return null
  let age = today.getFullYear() - born.getFullYear()
  const monthDelta = today.getMonth() - born.getMonth()
  if (monthDelta < 0 || (monthDelta === 0 && today.getDate() < born.getDate())) age -= 1
  return age >= 0 && age <= 130 ? age : null
}

type TargetInput = Pick<Profile, 'birthday' | 'gender' | 'height' | 'weight'> & { goal?: NutritionGoal }

/** Returns `null` when the profile is missing or out of the ranges the schema allows. */
export function calculateTargets(profile: TargetInput | null | undefined): NutritionTargets | null {
  if (!profile || (profile.gender !== 'MALE' && profile.gender !== 'FEMALE')) return null
  const { height, weight } = profile
  if (!Number.isFinite(height) || height <= 0 || height > 250) return null
  if (!Number.isFinite(weight) || weight <= 0 || weight > 250) return null

  const age = ageFromBirthday(profile.birthday)
  if (age === null) return null

  const goal = GOAL_FACTORS[profile.goal ?? 'NUTRITION_BALANCE']
  const bmr = 10 * weight + 6.25 * height - 5 * age + BMR_OFFSET[profile.gender]
  const dailyIntakeKcal = Math.round(bmr * 1.2 * goal.intake)
  if (dailyIntakeKcal <= 0 || dailyIntakeKcal > 10000) return null

  const weeklyActivityKcal = Math.round(dailyIntakeKcal * goal.burn * 7)
  const proteinG = round2(weight * goal.proteinPerKg)
  const fatG = round2((dailyIntakeKcal * goal.fat) / 9)
  const carbsG = round2(Math.max(0, dailyIntakeKcal - proteinG * 4 - fatG * 9) / 4)

  if (weeklyActivityKcal > 20000 || proteinG <= 0 || proteinG > 1000 || fatG <= 0 || fatG > 1000 || carbsG <= 0 || carbsG > 1500) return null

  return { age, bmr: round2(bmr), dailyIntakeKcal, weeklyActivityKcal, proteinG, carbsG, fatG }
}

export const GENDER_LABELS: Record<Gender, string> = {
  FEMALE: 'Female',
  MALE: 'Male',
}

/** Display order for the goal picker. */
export const GOAL_LABELS: Record<NutritionGoal, string> = {
  INCREASE_MUSCLE: 'Increase muscle',
  LOSE_WEIGHT: 'Lose weight',
  GAIN_WEIGHT: 'Gain weight',
  NUTRITION_BALANCE: 'Nutrition balance',
}

export function toGoal(value: unknown): NutritionGoal {
  return typeof value === 'string' && value in GOAL_FACTORS ? value as NutritionGoal : 'NUTRITION_BALANCE'
}
