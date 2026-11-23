import activityRows from '../data/activityReference.json'
import foodRows from '../data/foodReference.json'
import type { ActivityReference, FoodReferenceOption, LocationOption } from '../types'

const titleCase = (value: string) => value.replaceAll('_', ' ').replace(/\b\w/g, letter => letter.toUpperCase())

export const fallbackLocations: LocationOption[] = [
  { cityId: 1, country: 'Australia', city: 'Sydney', timezone: 'Australia/Sydney' },
  { cityId: 2, country: 'Australia', city: 'Melbourne', timezone: 'Australia/Melbourne' },
  { cityId: 3, country: 'Australia', city: 'Brisbane', timezone: 'Australia/Brisbane' },
  { cityId: 4, country: 'Australia', city: 'Perth', timezone: 'Australia/Perth' },
  { cityId: 5, country: 'Australia', city: 'Adelaide', timezone: 'Australia/Adelaide' },
  { cityId: 6, country: 'Australia', city: 'Canberra', timezone: 'Australia/Sydney' },
  { cityId: 7, country: 'Australia', city: 'Hobart', timezone: 'Australia/Hobart' },
  { cityId: 8, country: 'Australia', city: 'Darwin', timezone: 'Australia/Darwin' },
  { cityId: 9, country: 'Australia', city: 'Gold Coast', timezone: 'Australia/Brisbane' },
  { cityId: 10, country: 'Australia', city: 'Newcastle', timezone: 'Australia/Sydney' },
]

export const fallbackFoods: FoodReferenceOption[] = foodRows.map(row => ({
  id: Number(row.food_id),
  name: row.food_name,
  kcalPer100g: Number(row.kcal_per_100g),
  proteinGPer100g: Number(row.protein_g_per_100g),
  carbsGPer100g: Number(row.carbs_g_per_100g),
  fatGPer100g: Number(row.fat_g_per_100g),
  source: row.source,
}))

export const fallbackActivities: ActivityReference[] = activityRows.map(row => ({
  id: row.activity_name,
  name: titleCase(row.activity_name),
  detail1Name: titleCase(row.detail1_name),
  detail1Unit: row.detail1_unit,
  detail1Rate: Number(row.detail1_point_per_unit),
  detail1Cap: Number(row.detail1_max_scored_value),
  detail2Name: titleCase(row.detail2_name),
  detail2Unit: row.detail2_unit,
  detail2Rate: Number(row.detail2_point_per_unit),
  detail2Cap: Number(row.detail2_max_scored_value),
}))
