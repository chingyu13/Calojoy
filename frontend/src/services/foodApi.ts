import type { MealItem } from '../types'
import { ApiError, apiRequest } from './apiClient'

type FoodApiItem = {
  name: string
  amount: number
  unit: 'g' | 'ml'
  quantity: string
  calories: number
  proteinG: number
  carbsG: number
  fatG: number
}

type FoodApiResponse = {
  items: FoodApiItem[]
  totalCalories: number
}

type FoodApiError = { error?: string }

const SERVICE_OFFLINE_MESSAGE = 'Food estimation is unavailable right now. Try again, choose a reference food, or enter nutrition manually.'
const TOO_LARGE_MESSAGE = 'That photo is too large to analyse. Try a smaller one.'

function parseQuantity(quantity: string): { amount: number; unit: 'g' | 'ml' } | null {
  const match = quantity.trim().toLowerCase().match(/^([0-9]+(?:\.[0-9]+)?)\s*(kg|g|ml|l)?$/)
  if (!match) return null

  let amount = Number(match[1])
  const enteredUnit = match[2] || 'g'
  const unit: 'g' | 'ml' = enteredUnit === 'ml' || enteredUnit === 'l' ? 'ml' : 'g'
  if (enteredUnit === 'kg' || enteredUnit === 'l') amount *= 1000
  // Round before the range check: the backend drops items whose amount is 0,
  // which would silently shift every later item in the response.
  amount = Math.round(amount)
  if (!Number.isFinite(amount) || amount <= 0) return null
  return { amount, unit }
}

async function readResponse(response: Response): Promise<FoodApiResponse> {
  const rawBody = await response.text()
  let body: FoodApiResponse | FoodApiError = {}

  if (rawBody) {
    try {
      body = JSON.parse(rawBody) as FoodApiResponse | FoodApiError
    } catch {
      throw new Error(response.ok ? 'The food service returned an invalid response.' : SERVICE_OFFLINE_MESSAGE)
    }
  }

  if (!response.ok) {
    // Over Tomcat's 10 MB limit the server answers an empty 400 (or a 413) before our controller runs,
    // so there is no {error} body to show; without this it read as the service being down.
    if (response.status === 413 || (response.status === 400 && !rawBody)) throw new Error(TOO_LARGE_MESSAGE)
    throw new Error('error' in body && body.error ? body.error : SERVICE_OFFLINE_MESSAGE)
  }
  if (!('items' in body) || !Array.isArray(body.items)) {
    throw new Error('The food service returned an invalid response.')
  }
  return body
}

async function requestFoodApi(path: string, init: RequestInit): Promise<FoodApiResponse> {
  try {
    // Goes through apiClient so production uses VITE_API_BASE_URL (Railway).
    return await readResponse(await apiRequest(path, init))
  } catch (error) {
    if (error instanceof ApiError && error.offline) throw new Error(SERVICE_OFFLINE_MESSAGE)
    if (error instanceof TypeError) throw new Error(SERVICE_OFFLINE_MESSAGE)
    throw error
  }
}

/**
 * `source` carries the items the estimate was requested for. The calories
 * endpoint answers one item per request item in order, so reusing those ids
 * lets callers merge fresh numbers into an existing draft. Vision results have
 * no source items and get new ids.
 */
function toMealItems(items: FoodApiItem[], source: MealItem[] = []): MealItem[] {
  return items.map((item, index) => ({
    id: source[index]?.id ?? crypto.randomUUID(),
    name: item.name.replace(/\b\w/g, (letter) => letter.toUpperCase()),
    quantity: item.quantity || `${item.amount}${item.unit}`,
    calories: item.calories,
    // Drinks come back in ml; 1 ml ≈ 1 g is close enough for a food log
    weightG: item.unit === 'g' || item.unit === 'ml' ? item.amount : undefined,
    proteinG: item.proteinG,
    carbsG: item.carbsG,
    fatG: item.fatG,
    nutritionSource: 'AI',
  }))
}

function requireRecognisedFood(items: FoodApiItem[], message: string): FoodApiItem[] {
  if (!items.some((item) => Number.isFinite(item.calories) && item.calories > 0)) {
    throw new Error(message)
  }
  return items
}

export async function estimateMealCalories(items: MealItem[]): Promise<MealItem[]> {
  const requestItems = items.map((item) => {
    const name = item.name.trim()
    if (!name) throw new Error('Give every item a food name before estimating.')
    const quantity = parseQuantity(item.quantity)
    if (!quantity) throw new Error(`Use a quantity like “150 g” or “250 ml” for ${item.name || 'each item'}.`)
    return { name, ...quantity }
  })

  const result = await requestFoodApi('/food/calories', {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({ items: requestItems }),
  })
  const estimated = requireRecognisedFood(
    result.items,
    'No recognised food items were found. Check the food names and quantities.',
  )
  // Guard the index pairing rather than risk pinning one food's calories to another.
  if (estimated.length !== items.length) {
    throw new Error('The food service returned an unexpected number of items. Please try again.')
  }
  return toMealItems(estimated, items)
}

export async function analyseMealImage(file: File): Promise<MealItem[]> {
  const result = await requestFoodApi('/food/vision', {
    method: 'POST',
    headers: { 'Content-Type': file.type || 'application/octet-stream' },
    body: file,
  })
  return toMealItems(requireRecognisedFood(
    result.items,
    'No recognisable food was found in that photo. Try a clearer photo of the whole meal.',
  ))
}
