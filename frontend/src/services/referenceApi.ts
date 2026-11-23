import { apiJson } from './apiClient'
import { fallbackActivities, fallbackFoods, fallbackLocations } from './referenceFallbacks'
import type { ActivityReference, FoodReferenceOption, LocationOption } from '../types'

const titleCase = (value: string) => value.replaceAll('_', ' ').replace(/\b\w/g, letter => letter.toUpperCase())

type ActivityDto = {
  id: number
  name: string
  detail1Name: string
  detail1Unit: string
  detail1PointPerUnit: number
  detail1MaxScoredValue: number
  detail2Name?: string | null
  detail2Unit?: string | null
  detail2PointPerUnit: number
  detail2MaxScoredValue: number
}

export async function fetchLocations(): Promise<LocationOption[]> {
  const rows = await apiJson<LocationOption[]>('/references/locations')
  return rows?.length ? rows : fallbackLocations
}

export async function fetchFoodReferences(): Promise<FoodReferenceOption[]> {
  const rows = await apiJson<FoodReferenceOption[]>('/references/foods')
  return rows?.length ? rows : fallbackFoods
}

export async function fetchActivityReferences(): Promise<ActivityReference[]> {
  const rows = await apiJson<ActivityDto[]>('/references/activities')
  if (!rows?.length) return fallbackActivities
  return rows.map(row => ({
    id: row.name,
    serverId: row.id,
    name: titleCase(row.name),
    detail1Name: titleCase(row.detail1Name),
    detail1Unit: row.detail1Unit,
    detail1Rate: Number(row.detail1PointPerUnit),
    detail1Cap: Number(row.detail1MaxScoredValue),
    detail2Name: titleCase(row.detail2Name ?? ''),
    detail2Unit: row.detail2Unit ?? '',
    detail2Rate: Number(row.detail2PointPerUnit),
    detail2Cap: Number(row.detail2MaxScoredValue),
  }))
}
