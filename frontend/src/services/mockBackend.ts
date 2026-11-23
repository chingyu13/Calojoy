/**
 * In-browser stand-in for the Spring backend, for frontend-only work.
 *
 * Enabled by `npm run frontend:mock` (Vite mode `mock`, see `.env.mock`):
 * `apiRequest` then hands every call here instead of the network. Data lives in
 * this browser's localStorage, so nothing reaches a real database. It is never
 * bundled into a normal build — the import sits behind a compile-time flag.
 *
 * Sign-in accepts any email with a 6+ character password and creates the
 * account on first use, so there are no shared test credentials to remember.
 */
import activityRows from '../data/activityReference.json'
import { fallbackFoods, fallbackLocations } from './referenceFallbacks'

type MockUser = { id: number; email: string; password: string }
type Store = {
  nextId: number
  session: number | null
  users: MockUser[]
  profiles: Record<number, Record<string, unknown>>
  foodLogs: Record<string, unknown>[]
  activityLogs: Record<string, unknown>[]
  streakChallenges?: Record<string, unknown>[]
}

const KEY = 'calojoy-mock-backend-v1'
const LATENCY_MS = 450

function load(): Store {
  try {
    const raw = window.localStorage.getItem(KEY)
    if (raw) return JSON.parse(raw) as Store
  } catch {
    /* fall through to a fresh store */
  }
  return { nextId: 1, session: null, users: [], profiles: {}, foodLogs: [], activityLogs: [] }
}

function save(store: Store) {
  window.localStorage.setItem(KEY, JSON.stringify(store))
}

function json(body: unknown, status = 200): Response {
  return new Response(body == null ? '' : JSON.stringify(body), { status, headers: { 'Content-Type': 'application/json' } })
}

const unauthorized = () => json({ message: 'Please sign in again to continue.' }, 401)

async function readJson(init: RequestInit): Promise<Record<string, unknown>> {
  if (typeof init.body !== 'string' || !init.body) return {}
  try {
    return JSON.parse(init.body) as Record<string, unknown>
  } catch {
    return {}
  }
}

function now() {
  return new Date().toISOString().slice(0, 19)
}

const activities = activityRows.map((row, index) => ({
  id: index + 1,
  name: row.activity_name,
  detail1Name: row.detail1_name,
  detail1Unit: row.detail1_unit,
  detail1PointPerUnit: Number(row.detail1_point_per_unit),
  detail1MaxScoredValue: Number(row.detail1_max_scored_value),
  detail2Name: row.detail2_name,
  detail2Unit: row.detail2_unit,
  detail2PointPerUnit: Number(row.detail2_point_per_unit),
  detail2MaxScoredValue: Number(row.detail2_max_scored_value),
}))

/** Rough nutrition for the AI endpoints: a reference food when the name matches, else a generic plate. */
function estimate(name: string, amount: number, unit: 'g' | 'ml') {
  const key = name.trim().toLowerCase().replace(/\s+/g, '_')
  const ref = fallbackFoods.find(food => food.name === key || food.name.includes(key) || key.includes(food.name))
  const per = ref ?? { kcalPer100g: 150, proteinGPer100g: 6, carbsGPer100g: 20, fatGPer100g: 5 }
  const k = amount / 100
  const round = (n: number) => Math.round(n * 10) / 10
  return {
    name: ref ? ref.name.replaceAll('_', ' ') : name,
    amount,
    unit,
    quantity: `${amount}${unit}`,
    calories: round(per.kcalPer100g * k),
    proteinG: round(per.proteinGPer100g * k),
    carbsG: round(per.carbsGPer100g * k),
    fatG: round(per.fatGPer100g * k),
  }
}

function foodResult(items: ReturnType<typeof estimate>[]) {
  return json({ items, totalCalories: items.reduce((n, item) => n + item.calories, 0) })
}

export async function mockFetch(path: string, init: RequestInit = {}): Promise<Response> {
  await new Promise(resolve => window.setTimeout(resolve, LATENCY_MS))
  const method = (init.method ?? 'GET').toUpperCase()
  const [route] = path.split('?')
  const store = load()
  const user = store.users.find(u => u.id === store.session) ?? null

  // Auth
  if (route === '/user' && method === 'GET') return user ? json({ id: user.id, email: user.email, username: user.email }) : unauthorized()
  if (route === '/user' && method === 'POST') {
    const body = await readJson(init)
    const email = String(body.email ?? '').trim().toLowerCase()
    if (store.users.some(u => u.email === email)) return json({ message: 'That email is already registered.' }, 409)
    const created = { id: store.nextId++, email, password: String(body.password ?? '') }
    store.users.push(created)
    save(store)
    return json({ id: created.id, email: created.email, username: created.email }, 201)
  }
  if (route === '/login' && method === 'POST') {
    const form = new URLSearchParams(typeof init.body === 'string' ? init.body : '')
    const email = (form.get('username') ?? '').trim().toLowerCase()
    const password = form.get('password') ?? ''
    if (!email.includes('@') || password.length < 6) return json(null, 302)
    let account = store.users.find(u => u.email === email)
    if (!account) {
      account = { id: store.nextId++, email, password }
      store.users.push(account)
    }
    if (account.password !== password) return json(null, 302)
    store.session = account.id
    save(store)
    return json(null, 302)
  }
  if (route === '/logout' && method === 'POST') {
    store.session = null
    save(store)
    return json(null, 302)
  }

  // Reference data is public
  if (route === '/references/locations') return json(fallbackLocations)
  if (route === '/references/foods') return json(fallbackFoods)
  if (route === '/references/activities') return json(activities)

  if (!user) return unauthorized()

  // Profile
  if (route === '/user/profile' && method === 'GET') return json(store.profiles[user.id] ?? null)
  if (route === '/user/profile' && method === 'PUT') {
    const body = await readJson(init)
    const city = fallbackLocations.find(location => location.cityId === Number(body.cityId)) ?? null
    store.profiles[user.id] = { ...body, id: user.id, city, avatar: store.profiles[user.id]?.avatar ?? null }
    save(store)
    return json(store.profiles[user.id])
  }
  if (route === '/user/avatar' && method === 'PUT') {
    const body = await readJson(init)
    store.profiles[user.id] = { ...store.profiles[user.id], avatar: typeof body.avatar === 'string' ? body.avatar : null }
    save(store)
    return new Response(null, { status: 204 })
  }

  // The mock never calculates targets, so the screens fall back to the local formula.
  if (route === '/user/nutrition-targets' && method === 'GET') return json([])

  // Food and activity logs
  const logRoute = route.match(/^\/log\/(food|activity)(?:\/(\d+))?$/)
  if (logRoute) {
    const [, kind, id] = logRoute
    const rows = kind === 'food' ? store.foodLogs : store.activityLogs
    const idKey = kind === 'food' ? 'id' : 'activityLogId'
    const mine = rows.filter(row => row.userId === user.id && !row.deletedAt)
    if (method === 'GET' && !id) return json(mine)
    const index = id ? rows.findIndex(row => String(row[idKey]) === id && row.userId === user.id) : -1
    if (method === 'DELETE') {
      if (index < 0) return json({ message: 'Not found.' }, 404)
      rows[index] = { ...rows[index], deletedAt: now() }
      save(store)
      return new Response(null, { status: 204 })
    }
    const body = await readJson(init)
    if (kind === 'food' && Array.isArray(body.foodLogItems)) {
      body.foodLogItems = body.foodLogItems.map(item => ({ ...item, id: store.nextId++ }))
    }
    if (method === 'POST' && !id) {
      const row = { ...body, [idKey]: store.nextId++, userId: user.id, createdAt: now(), updatedAt: now() }
      rows.push(row)
      save(store)
      return json(row, 201)
    }
    if (method === 'PUT' && index >= 0) {
      rows[index] = { ...rows[index], ...body, updatedAt: now() }
      save(store)
      return json(rows[index])
    }
    return json({ message: 'Not found.' }, 404)
  }

  // AI food estimates — canned, so photo and calorie flows can be clicked through offline
  if (route === '/food/calories' && method === 'POST') {
    const body = await readJson(init)
    const items = Array.isArray(body.items) ? body.items as { name: string; amount: number; unit: 'g' | 'ml' }[] : []
    return foodResult(items.map(item => estimate(item.name, Number(item.amount) || 100, item.unit === 'ml' ? 'ml' : 'g')))
  }
  if (route === '/food/vision' && method === 'POST') {
    return foodResult([estimate('chicken breast', 150, 'g'), estimate('white rice', 200, 'g'), estimate('broccoli', 80, 'g')])
  }

  // XP and streaks. The mock does not score logs, so there are never any XP rows.
  if (route === '/xp' && method === 'GET') return json([])
  // Set localStorage 'calojoy-mock-level' to try the level rewards (e.g. the avatar picker).
  if (route === '/xp/level' && method === 'GET') return json(Number(window.localStorage.getItem('calojoy-mock-level')) || 1)
  if (route === '/streak-challenge/history' && method === 'GET') {
    const mine = (store.streakChallenges ?? []).filter(row => row.userId === user.id)
    return json(mine.slice().reverse())
  }
  if (route === '/streak-challenge' && method === 'PUT') {
    const body = await readJson(init)
    const row = {
      id: store.nextId++,
      userId: user.id,
      startedAt: now().slice(0, 10),
      appLastActiveDate: null,
      appStreakTarget: Number(body.appStreakTarget),
      status: 'ONGOING',
      completedAt: null,
    }
    store.streakChallenges = [...(store.streakChallenges ?? []), row]
    save(store)
    return json(row, 201)
  }

  // Community
  if (route === '/friendships' && method === 'GET') return json([])
  if (route === '/friendships/activity' && method === 'GET') return json([])
  if (route === '/quests' && method === 'GET') return json([])
  if (route === '/invitations' && method === 'GET') return json([])
  if (route === '/competition/current') return json(null)
  if (route.startsWith('/user/search')) return json([])

  return json({ message: `Mock backend has no ${method} ${route}.` }, 404)
}
