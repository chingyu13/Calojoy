/**
 * Food and activity logs against Spring `LogController` (`/log/...`).
 */
import { apiJson, apiRequest, postJson, putJson } from './apiClient'
import { activityReferences } from './businessRules'
import type { Activity, Meal, MealItem } from '../types'

type FoodLogItemDto = {
  id?: number
  foodId?: number | null
  foodName: string
  weightG: number
  calories: number
  proteinG: number
  carbsG: number
  fatG: number
  nutritionSource: string
}

type FoodLogDto = {
  id: number
  eventAt: string
  createdAt?: string
  updatedAt?: string
  deletedAt?: string | null
  foodLogItems?: FoodLogItemDto[]
  totalCalories?: string
}

type ActivityLogDto = {
  activityLogId: number
  activityId: number
  detail1Value: number
  detail2Value?: number | null
  caloriesBurned?: number | null
  notes?: string | null
  eventAt: string
  createdAt?: string
  updatedAt?: string
  deletedAt?: string | null
}

/** Local wall-clock for Spring `LocalDateTime` (no timezone suffix). */
export function toApiDateTime(value: string): string {
  const d = new Date(value)
  const p = (n: number) => String(n).padStart(2, '0')
  return `${d.getFullYear()}-${p(d.getMonth() + 1)}-${p(d.getDate())}T${p(d.getHours())}:${p(d.getMinutes())}:${p(d.getSeconds())}`
}

function mapNutritionSource(source?: string): string {
  switch ((source ?? 'Manual').replaceAll('_', '').toLowerCase()) {
    case 'db':
      return 'DB'
    case 'ai':
      return 'AI'
    case 'externalapi':
      return 'EXTERNAL_API'
    case 'others':
    case 'other':
      return 'OTHERS'
    default:
      return 'MANUAL'
  }
}

function fromNutritionSource(source?: string): MealItem['nutritionSource'] {
  switch ((source ?? '').toUpperCase()) {
    case 'DB':
      return 'DB'
    case 'AI':
      return 'AI'
    case 'EXTERNAL_API':
      return 'ExternalAPI'
    case 'OTHERS':
      return 'Others'
    default:
      return 'Manual'
  }
}

function toFoodBody(meal: Pick<Meal, 'eventAt' | 'items' | 'deletedAt'>) {
  return {
    eventAt: toApiDateTime(meal.eventAt || new Date().toISOString()),
    deletedAt: meal.deletedAt ? toApiDateTime(meal.deletedAt) : null,
    foodLogItems: meal.items.map((item) => ({
      foodId: item.foodId ?? null,
      foodName: item.name,
      weightG: item.weightG ?? 100,
      calories: item.calories,
      proteinG: item.proteinG ?? 0,
      carbsG: item.carbsG ?? 0,
      fatG: item.fatG ?? 0,
      nutritionSource: mapNutritionSource(item.nutritionSource),
    })),
  }
}

function fromFoodDto(dto: FoodLogDto): Meal {
  return {
    id: String(dto.id),
    items: (dto.foodLogItems ?? []).map((item, index) => ({
      id: item.id != null ? String(item.id) : `item-${index}`,
      name: item.foodName,
      quantity: `${item.weightG} g`,
      calories: item.calories,
      weightG: item.weightG,
      proteinG: item.proteinG,
      carbsG: item.carbsG,
      fatG: item.fatG,
      foodId: item.foodId ?? undefined,
      nutritionSource: fromNutritionSource(item.nutritionSource),
    })),
    eventAt: dto.eventAt,
    createdAt: dto.createdAt,
    updatedAt: dto.updatedAt,
    deletedAt: dto.deletedAt ?? undefined,
  }
}

function toActivityBody(activity: Activity) {
  const ref = activityReferences.find((row) => row.id === activity.activityId)
  const activityId = ref?.serverId
  if (!activityId) {
    throw new Error('Choose an activity from the server catalogue before saving.')
  }
  return {
    activityId,
    detail1Value: activity.detail1Value,
    detail2Value: activity.detail2Value ?? null,
    caloriesBurned: activity.caloriesBurned ?? null,
    notes: activity.note?.trim() || null,
    eventAt: toApiDateTime(activity.eventAt || new Date().toISOString()),
  }
}

function fromActivityDto(dto: ActivityLogDto): Activity {
  const ref = activityReferences.find((row) => row.serverId === dto.activityId)
  return {
    id: String(dto.activityLogId),
    type: ref?.name ?? `Activity ${dto.activityId}`,
    activityId: ref?.id ?? String(dto.activityId),
    detail1Value: dto.detail1Value,
    detail2Value: dto.detail2Value ?? undefined,
    caloriesBurned: dto.caloriesBurned ?? undefined,
    note: dto.notes ?? undefined,
    startTime: new Date(dto.eventAt).toLocaleTimeString(),
    duration: ref?.detail1Unit === 'minutes'
      ? dto.detail1Value
      : ref?.detail2Unit === 'minutes'
        ? dto.detail2Value ?? 0
        : 0,
    xp: 0,
    eventAt: dto.eventAt,
    createdAt: dto.createdAt,
    updatedAt: dto.updatedAt,
    deletedAt: dto.deletedAt ?? undefined,
  }
}

export function isServerLogId(id: string | undefined): boolean {
  return Boolean(id && /^\d+$/.test(id))
}

export async function fetchFoodLogs(page = 0, limit = 100): Promise<Meal[]> {
  const rows = await apiJson<FoodLogDto[]>(`/log/food?page=${page}&limit=${limit}`)
  return (rows ?? []).map(fromFoodDto)
}

export async function fetchActivityLogs(page = 0, limit = 100): Promise<Activity[]> {
  const rows = await apiJson<ActivityLogDto[]>(`/log/activity?page=${page}&limit=${limit}`)
  return (rows ?? []).map(fromActivityDto)
}

export async function createFoodLog(meal: Meal): Promise<Meal> {
  const saved = await postJson<FoodLogDto>('/log/food', toFoodBody(meal))
  if (!saved) throw new Error('The server did not return the saved food log.')
  return fromFoodDto(saved)
}

export async function updateFoodLog(id: string, meal: Meal): Promise<Meal> {
  const saved = await putJson<FoodLogDto>(`/log/food/${id}`, toFoodBody(meal))
  if (!saved) throw new Error('The server did not return the updated food log.')
  return fromFoodDto(saved)
}

export async function createActivityLog(activity: Activity): Promise<Activity> {
  const saved = await postJson<ActivityLogDto>('/log/activity', toActivityBody(activity))
  if (!saved) throw new Error('The server did not return the saved activity log.')
  return fromActivityDto(saved)
}

export async function updateActivityLog(id: string, activity: Activity): Promise<Activity> {
  const saved = await putJson<ActivityLogDto>(`/log/activity/${id}`, toActivityBody(activity))
  if (!saved) throw new Error('The server did not return the updated activity log.')
  return fromActivityDto(saved)
}

export async function deleteFoodLog(id: string): Promise<void> {
  const response = await apiRequest(`/log/food/${id}`, { method: 'DELETE' })
  if (!response.ok && response.status !== 204) {
    throw new Error('Could not delete that food log.')
  }
}

export async function deleteActivityLog(id: string): Promise<void> {
  const response = await apiRequest(`/log/activity/${id}`, { method: 'DELETE' })
  if (!response.ok && response.status !== 204) {
    throw new Error('Could not delete that activity log.')
  }
}
