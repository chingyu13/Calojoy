import { apiJson, putJson } from './apiClient'
import { toGoal } from './nutrition'
import type { Gender, LocationOption, Profile, ServerNutritionTarget, TargetSnapshot } from '../types'

type NutritionTargetDto = {
  calculatedAt: string
  weeklyCalorieBurnTargetKcal: number
  dailyCalorieIntakeTargetKcal: number
  dailyProteinG: number
  dailyCarbsG: number
  dailyFatG: number
}

// ProfileResponse.java
type ProfileDto = {
  name?: string | null
  username?: string | null
  mobile?: string | null
  bioGender?: string | null
  dateOfBirth?: string | number[] | null
  heightCm?: number | null
  weightKg?: number | null
  goal?: string | null
  city?: LocationOption | null
  nutritionTarget?: NutritionTargetDto | null
  avatar?: string | null
}

export const EMPTY_PROFILE: Profile = {
  name: '',
  username: '',
  email: '',
  birthday: '2000-01-01',
  gender: '',
  height: 170,
  weight: 70,
  goal: 'NUTRITION_BALANCE',
  mobile: '',
  location: '',
}

export function toGender(value: unknown): Gender | '' {
  const text = String(value ?? '').trim().toUpperCase()
  if (text.startsWith('M')) return 'MALE'
  if (text.startsWith('F')) return 'FEMALE'
  return ''
}

function toIsoDate(value: ProfileDto['dateOfBirth']): string {
  if (Array.isArray(value) && value.length >= 3) {
    const [year, month, day] = value
    return `${year}-${String(month).padStart(2, '0')}-${String(day).padStart(2, '0')}`
  }
  if (typeof value === 'string' && value.trim()) return value.slice(0, 10)
  return EMPTY_PROFILE.birthday
}

function toNumber(value: unknown, fallback: number): number {
  const parsed = Number(value)
  return Number.isFinite(parsed) && parsed > 0 ? parsed : fallback
}

function fromTargetDto(dto: NutritionTargetDto | null | undefined): ServerNutritionTarget | undefined {
  if (!dto) {
    return undefined
  }

  return {
    calculatedAt: dto.calculatedAt,
    dailyIntakeKcal: Math.round(dto.dailyCalorieIntakeTargetKcal),
    weeklyActivityKcal: Math.round(dto.weeklyCalorieBurnTargetKcal),
    proteinG: dto.dailyProteinG,
    carbsG: dto.dailyCarbsG,
    fatG: dto.dailyFatG,
  }
}

export function fromDto(dto: ProfileDto, email: string): Profile {
  return {
    name: dto.name?.trim() || email.split('@')[0] || 'New user',
    username: dto.username?.trim() || '',
    email,
    birthday: toIsoDate(dto.dateOfBirth),
    gender: toGender(dto.bioGender),
    height: toNumber(dto.heightCm, EMPTY_PROFILE.height),
    weight: toNumber(dto.weightKg, EMPTY_PROFILE.weight),
    goal: toGoal(dto.goal),
    mobile: dto.mobile?.trim() || '',
    location: dto.city?.city?.trim() || '',
    cityId: dto.city?.cityId,
    country: dto.city?.country,
    timezone: dto.city?.timezone,
    nutritionTarget: fromTargetDto(dto.nutritionTarget),
    avatar: dto.avatar ?? undefined,
  }
}

function toDto(profile: Profile) {
  return {
    name: profile.name.trim(),
    // Backend defaults username to email when this is left blank.
    username: profile.username?.trim() || undefined,
    mobile: profile.mobile?.trim() || null,
    bioGender: profile.gender,
    dateOfBirth: profile.birthday,
    heightCm: profile.height,
    weightKg: profile.weight,
    goal: profile.goal,
    cityId: profile.cityId,
  }
}

export async function fetchProfile(email: string): Promise<Profile | null> {
  const dto = await apiJson<ProfileDto | null>('/user/profile')
  if (!dto || typeof dto !== 'object') return null
  if (dto.dateOfBirth == null && dto.heightCm == null) return null
  return fromDto(dto, email)
}

// Every target the backend has calculated, oldest first.
export async function fetchNutritionTargets(): Promise<TargetSnapshot[]> {
  const rows = await apiJson<NutritionTargetDto[]>('/user/nutrition-targets')

  return (rows ?? []).map((row) => {
    const { calculatedAt, ...targets } = fromTargetDto(row)!
    return { calculatedAt, targets }
  })
}

/** Saves the profile picture on its own; null goes back to the default face. */
export async function saveAvatar(avatar: string | null): Promise<void> {
  await putJson('/user/avatar', { avatar })
}

export async function saveProfile(profile: Profile): Promise<Profile> {
  const saved = await putJson<ProfileDto>('/user/profile', toDto(profile))
  return saved ? fromDto(saved, profile.email) : profile
}
