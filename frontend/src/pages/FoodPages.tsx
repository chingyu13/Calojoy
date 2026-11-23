import { useEffect, useRef, useState, type ChangeEvent, type FormEvent } from 'react'
import { Check, Plus, RotateCcw, Trash2 } from 'lucide-react'
import { Link, Navigate, useLocation, useNavigate } from 'react-router-dom'
import { AppShell } from '../components/AppShell'
import { Button, Field, PageHeader } from '../components/UI'
import { BalancePanel, EmptyState } from '../components/ProgressUI'
import { LogHistory } from '../components/LogHistory'
import { Mascot } from '../components/Mascot'
import { InviteMatchPrompt, rememberMealPhoto } from '../components/Invitations'
import { analyseMealImage, estimateMealCalories } from '../services/foodApi'
import { compressPhoto } from '../services/photo'
import { dateKey, eventError, eventOf, localInput, mealLabel, needsNutrition, nutritionBalance, nutritionBase, nutritionXp, rescaleItem, round, signedXp, titleCase, validateFood } from '../services/businessRules'
import { fetchFoodReferences } from '../services/referenceApi'
import { fallbackFoods } from '../services/referenceFallbacks'
import { useAppStore } from '../store/AppStore'
import type { FoodReferenceOption, MealItem } from '../types'

function newItem(): MealItem {
  return { id: crypto.randomUUID(), name: '', quantity: '', calories: 0, nutritionSource: 'Manual' }
}

function portion(item: MealItem, weight: number, references: FoodReferenceOption[]): MealItem {
  const ref = references.find(row => row.id === item.foodId)
  if (!ref) return { ...item, weightG: weight, quantity: `${weight} g` }
  return {
    ...item,
    weightG: weight,
    quantity: `${weight} g`,
    calories: round(ref.kcalPer100g * weight / 100),
    proteinG: round(ref.proteinGPer100g * weight / 100),
    carbsG: round(ref.carbsGPer100g * weight / 100),
    fatG: round(ref.fatGPer100g * weight / 100),
  }
}

export function FoodLogPage() {
  const { state, startMeal } = useAppStore()
  return (
    <AppShell active="food" className="food-shell">
      <header className="log-hero">
        <div>
          <h1>Food history</h1>
          <p>Past entries from the last 48 hours stay editable.</p>
        </div>
        <Link className="button primary" to="/food" onClick={() => startMeal()}>Log food</Link>
      </header>
      <BalancePanel balance={{ ...nutritionBalance(state.meals, dateKey(), state.targets), points: nutritionXp(state.ledger, dateKey()) }} />
      <LogHistory kind="food" />
    </AppShell>
  )
}

export function FoodEntryPage() {
  const navigate = useNavigate()
  const { state, setDraftMeal, setMealEventAt, startMeal } = useAppStore()
  const [items, setItems] = useState<MealItem[]>(state.draftMeal.length ? state.draftMeal : [newItem()])
  const [at, setAt] = useState(localInput(state.draftMealEventAt || new Date()))
  const [error, setError] = useState('')
  const [busy, setBusy] = useState(false)
  const [references, setReferences] = useState<FoodReferenceOption[]>(fallbackFoods)

  useEffect(() => {
    if (!state.draftMeal.length && !state.editingMealId) {
      startMeal()
      rememberMealPhoto(null)
    }
  }, [])

  useEffect(() => { setDraftMeal(items) }, [items])
  useEffect(() => {
    let active = true
    void fetchFoodReferences()
      .then(rows => { if (active) setReferences(rows) })
      .catch(() => {})
    return () => { active = false }
  }, [])

  // The serving that gram changes scale from, for items not on the food list (AI or
  // typed); see nutritionBase. Scaling from the whole serving and rounding last keeps
  // 14 g fat in 550 g at 7 g in 275 g.
  const bases = useRef(new Map<string, MealItem>())
  const regram = (item: MealItem, weight: number | undefined): Partial<MealItem> => {
    const base = nutritionBase(bases.current.get(item.id), item)
    if (base) bases.current.set(item.id, base)
    if (weight == null) return { weightG: undefined }
    if (references.some(row => row.id === item.foodId)) return portion(item, weight, references)
    if (!base) return { weightG: weight, quantity: `${weight} g` }
    // Only the numbers come from the base; the name and source stay the item's own.
    const { quantity, calories, proteinG, carbsG, fatG } = rescaleItem(base, weight)
    return { weightG: weight, quantity, calories, proteinG, carbsG, fatG }
  }
  // Clearing kcal asks for it to be worked out again, so the numbers that went with it
  // go too. Kcal typed in (0 included) is kept as typed, even for an item with no macros.
  const typedKcal = useRef(new Set<string>())
  const changeKcal = (item: MealItem, raw: string) => {
    bases.current.delete(item.id)
    if (raw === '') {
      typedKcal.current.delete(item.id)
      return update(item.id, { calories: 0, proteinG: undefined, carbsG: undefined, fatG: undefined, foodId: undefined, nutritionSource: 'Manual' })
    }
    typedKcal.current.add(item.id)
    update(item.id, { calories: Number(raw), foodId: undefined, nutritionSource: 'Manual' })
  }
  const kcalMissing = (item: MealItem) => needsNutrition(item) && !typedKcal.current.has(item.id)

  const update = (id: string, patch: Partial<MealItem>) =>
    setItems(current => current.map(i => (i.id === id ? { ...i, ...patch } : i)))

  const review = async (e: FormEvent) => {
    e.preventDefault()
    setError('')
    try {
      const err = eventError(at)
      if (err) throw new Error(err)
      let prepared = items.map(i => ({
        ...i,
        quantity: i.weightG ? `${i.weightG} g` : i.quantity,
        nutritionSource: i.nutritionSource || 'Manual',
      }))
      // Items with no kcal (not a database match, not typed in) are estimated
      // by the AI on submit, so the user never has to know calorie values.
      // Items that already have kcal are left alone and not sent.
      const missing = prepared.filter(kcalMissing)
      if (missing.length) {
        setBusy(true)
        const estimated = new Map((await estimateMealCalories(missing)).map(i => [i.id, { ...i, weightG: i.weightG ?? prepared.find(p => p.id === i.id)?.weightG, nutritionSource: 'AI' as const }]))
        prepared = prepared.map(i => estimated.get(i.id) ?? i)
        setItems(prepared)
      }
      validateFood(prepared)
      setDraftMeal(prepared)
      setMealEventAt(new Date(at).toISOString())
      navigate('/food/review')
    } catch (err) {
      setError(err instanceof Error ? err.message : 'Check the food details.')
    } finally {
      setBusy(false)
    }
  }

  const estimate = async () => {
    setBusy(true)
    setError('')
    try {
      const result = await estimateMealCalories(items)
      setItems(result.map(i => ({
        ...i,
        weightG: /^[\d.]+\s*g$/i.test(i.quantity.trim()) ? Number(i.quantity.match(/^[\d.]+/)?.[0]) : i.weightG,
        nutritionSource: 'AI',
      })))
    } catch (err) {
      setError(err instanceof Error ? err.message : 'Could not estimate food.')
    } finally {
      setBusy(false)
    }
  }

  const matchReference = (id: string, name: string) => {
    const ref = references.find(row => row.name.toLowerCase() === name.trim().toLowerCase())
    if (ref) {
      const weight = items.find(i => i.id === id)?.weightG || 100
      update(id, portion({ ...items.find(i => i.id === id)!, foodId: ref.id, name: titleCase(ref.name), nutritionSource: 'DB' }, weight, references))
    } else {
      update(id, { name, foodId: undefined, nutritionSource: 'Manual' })
    }
  }

  return (
    <AppShell active="food" className="food-shell figma-food">
      <header className="fj-food-head">
        <div>
          <h1>{state.editingMealId ? 'Edit food' : 'Log Food'}</h1>
          <div className="fj-food-meta">
            <span className="fj-pill green">{at ? mealLabel(at) : 'Meal'}</span>
            <time>{at ? new Date(at).toLocaleTimeString([], { hour: 'numeric', minute: '2-digit' }) : ''}</time>
          </div>
        </div>
        <Field
          label="When"
          type="datetime-local"
          required
          min={localInput(new Date(Date.now() - 48 * 3600000))}
          max={localInput()}
          value={at}
          onChange={e => { setAt(e.target.value); setMealEventAt(e.target.value) }}
        />
      </header>

      <button type="button" className="fj-viewfinder" onClick={() => { setDraftMeal(items); setMealEventAt(at); navigate('/food/capture') }}>
        <Mascot expression="curious" size={96} watch />
        <span>Take a photo</span>
      </button>

      <div className="fj-or-line"><i /><span>OR ENTER MANUALLY</span><i /></div>

      <form className="fj-food-form" onSubmit={review}>
        <section className="fj-card fj-food-table">
          <div className="fj-food-table-label"><i /><span>Food Items</span></div>
          <div className="fj-food-cols" aria-hidden="true">
            <span>Item</span><span>Portion</span><span>kcal</span>
          </div>
          {items.map((item, index) => (
            <div className="fj-food-row" key={item.id}>
              <input
                aria-label={`Food ${index + 1} name`}
                placeholder="Food"
                maxLength={150}
                value={item.name}
                onChange={e => update(item.id, { name: e.target.value, foodId: undefined, nutritionSource: 'Manual' })}
                onBlur={e => matchReference(item.id, e.target.value)}
                required
              />
              <input
                aria-label={`Food ${index + 1} portion grams`}
                placeholder="g"
                type="number"
                min="0.01"
                max="20000"
                step="0.01"
                value={item.weightG ?? ''}
                onChange={e => {
                  update(item.id, regram(item, e.target.value === '' ? undefined : Number(e.target.value)))
                }}
                required
              />
              <input
                aria-label={`Food ${index + 1} calories`}
                className={item.calories ? 'kcal-filled' : ''}
                placeholder="auto"
                type="number"
                min="0"
                max="20000"
                step="0.01"
                value={kcalMissing(item) ? '' : item.calories}
                onChange={e => changeKcal(item, e.target.value)}
              />
              {items.length > 1 && (
                <button type="button" className="fj-row-remove" aria-label={`Remove food ${index + 1}`} onClick={() => setItems(items.filter(i => i.id !== item.id))}>
                  <Trash2 size={14} />
                </button>
              )}
            </div>
          ))}
          <button type="button" className="fj-add-item" onClick={() => setItems([...items, newItem()])}>
            <span><Plus size={12} /></span> Add another item
          </button>
        </section>

        {error && <p className="form-error" role="alert">{error}</p>}
        <div className="fj-food-actions">
          <button type="button" className="text-link" disabled={busy || items.some(i => !i.name.trim() || !i.weightG)} onClick={() => void estimate()}>
            {busy ? 'Estimating…' : 'Estimate calories'}
          </button>
          <Button type="submit" disabled={busy}>{busy ? 'Estimating…' : 'Complete'}</Button>
        </div>
        <p className="help-note compact"><Link to="/food/history">View food history</Link></p>
      </form>
    </AppShell>
  )
}

export function CapturePage() {
  const navigate = useNavigate()
  const { state, setDraftMeal, setMealEventAt } = useAppStore()
  const fileRef = useRef<HTMLInputElement>(null)
  const [preview, setPreview] = useState('')
  const [selectedFile, setSelectedFile] = useState<File | null>(null)
  const [analysing, setAnalysing] = useState(false)
  const [error, setError] = useState('')

  useEffect(() => () => { if (preview) URL.revokeObjectURL(preview) }, [preview])

  useEffect(() => {
    // Prefer the device camera when available.
    fileRef.current?.click()
  }, [])

  const chooseImage = (event: ChangeEvent<HTMLInputElement>) => {
    const file = event.target.files?.[0]
    if (file) {
      setSelectedFile(file)
      setPreview(URL.createObjectURL(file))
      setError('')
    }
  }

  const analyse = async () => {
    if (!selectedFile) return fileRef.current?.click()
    setAnalysing(true)
    setError('')
    try {
      // Shrink the original first; a browser that cannot decode the file (HEIC off-Safari) sends it as is.
      const photo = await compressPhoto(selectedFile).catch(() => selectedFile)
      const detectedItems = await analyseMealImage(photo)
      rememberMealPhoto(photo)
      setDraftMeal(detectedItems)
      if (!state.draftMealEventAt) setMealEventAt(new Date().toISOString())
      navigate('/food/review')
    } catch (requestError) {
      setError(requestError instanceof Error ? requestError.message : 'Photo analysis failed. Please try again.')
    } finally {
      setAnalysing(false)
    }
  }

  return (
    <AppShell active="food" className="food-shell figma-food">
      <PageHeader title="Capture" subtitle="Take a photo, then check the foods and portions before saving." back />
      <button type="button" className={`capture-frame ${preview ? 'has-image' : ''}`} onClick={() => fileRef.current?.click()}>
        {preview ? <img src={preview} alt="Selected meal" /> : (
          <div>
            <Mascot expression="curious" size={110} watch />
            <strong>Open camera</strong>
            <p>Take a clear photo from above for the best estimate.</p>
          </div>
        )}
      </button>
      <input ref={fileRef} className="visually-hidden" type="file" accept="image/*" capture="environment" onChange={chooseImage} />
      <div className="capture-tips"><span>Good light</span><i /><span>Whole plate visible</span><i /><span>No filters</span></div>
      <div className="capture-actions">
        {error && <p className="form-error" role="alert">{error}</p>}
        <Button onClick={analyse} disabled={analysing}>{analysing ? 'Analysing your meal…' : preview ? 'Confirm' : 'Choose or take photo'}</Button>
        {preview && <Button variant="secondary" onClick={() => fileRef.current?.click()}><RotateCcw size={17} /> Retake</Button>}
      </div>
    </AppShell>
  )
}

// Accent an item's row by whichever macro it has the most of, so a
// protein-heavy item reads differently from a carb-heavy one at a glance.
// Falls back to a neutral outline when no macro is known (manual entries).
const MACRO_ACCENT: Record<'Protein' | 'Carbs' | 'Fat', string> = {
  Protein: 'var(--coral)',
  Carbs: 'var(--blue)',
  Fat: '#4caf82',
}
function dominantMacro(item: MealItem): 'Protein' | 'Carbs' | 'Fat' | null {
  const known = (['Protein', 'Carbs', 'Fat'] as const)
    .map(label => [label, { Protein: item.proteinG, Carbs: item.carbsG, Fat: item.fatG }[label]] as const)
    .filter((entry): entry is [typeof entry[0], number] => entry[1] != null)
  if (!known.length) return null
  return known.reduce((max, entry) => (entry[1] > max[1] ? entry : max))[0]
}

export function FoodReviewPage() {
  const navigate = useNavigate()
  const { state, setDraftMeal, saveMeal } = useAppStore()
  const [error, setError] = useState('')
  const [busy, setBusy] = useState(false)
  // A successful save clears the draft before navigate('/food/logged') runs.
  // While busy, render nothing rather than letting this guard win that race.
  if (!state.draftMeal.length || !state.draftMealEventAt) return busy ? null : <Navigate to="/food" replace />
  const at = state.draftMealEventAt
  const day = dateKey(at)
  const preview = { id: 'preview', type: mealLabel(at), time: '', items: state.draftMeal, xp: 0, eventAt: at }
  const meals = [...state.meals.filter(m => m.id !== state.editingMealId), preview]
  // Preview only: the backend scores the saved log against the target for that day.
  const balance = nutritionBalance(meals, day, state.targets)
  const totalKcal = state.draftMeal.reduce((n, i) => n + (i.calories || 0), 0)

  const removeItem = (id: string) => setDraftMeal(state.draftMeal.filter(i => i.id !== id))
  const editItem = (id: string) => navigate('/food/edit', { state: { itemId: id } })
  const addItem = () => {
    const item = newItem()
    setDraftMeal([...state.draftMeal, item])
    navigate('/food/edit', { state: { itemId: item.id } })
  }

  return (
    <AppShell active="food">
      <PageHeader title="Review food entry" subtitle={new Date(at).toLocaleString()} back />
      <div className="review-hero">
        {/* A meal that is a big share of the day gets a surprised look. */}
        <div className="review-icon"><Mascot expression={state.targets && totalKcal > state.targets.dailyIntakeKcal * 0.4 ? 'surprised' : 'curious'} size={40} /></div>
        <div>
          <strong>Here's what I spotted!</strong>
          <small>Review and confirm your meal items below.</small>
        </div>
        <span>{state.draftMeal.length} item{state.draftMeal.length === 1 ? '' : 's'}</span>
      </div>
      <div className="review-list">
        {state.draftMeal.map(i => {
          const macro = dominantMacro(i)
          const accent = macro ? MACRO_ACCENT[macro] : 'var(--line)'
          const amount = i.weightG != null ? `${i.weightG} g` : i.quantity
          return (
            // A plain div, not a button, because it holds a real button (the
            // trash icon) — a button inside a button is invalid HTML. The row
            // itself carries the click and matches Figma's single trash icon.
            <article
              key={i.id}
              role="button"
              tabIndex={0}
              style={{ borderLeft: `4px solid ${accent}`, cursor: 'pointer' }}
              onClick={() => editItem(i.id)}
              onKeyDown={e => { if (e.key === 'Enter') editItem(i.id) }}
            >
              <div>
                <strong>{i.name || 'Untitled item'}</strong>
                <small>Estimated {amount}{macro ? ` · ${macro}` : ''}</small>
                {i.proteinG != null && <small>Protein {round(i.proteinG)} g · Carbs {round(i.carbsG ?? 0)} g · Fat {round(i.fatG ?? 0)} g</small>}
              </div>
              {/* A <span>, not a <div> — ".review-list article > div" forces a
                  column layout meant for the name/caption block on the left;
                  a sibling <div> here would inherit it too. */}
              <span style={{ display: 'flex', flexShrink: 0, alignItems: 'center', gap: 6 }}>
                <b style={{ color: accent }}>≈{i.calories} kcal</b>
                <button
                  type="button"
                  className="icon-button sm"
                  aria-label={`Remove ${i.name || 'item'}`}
                  onClick={e => { e.stopPropagation(); removeItem(i.id) }}
                >
                  <Trash2 size={14} />
                </button>
              </span>
            </article>
          )
        })}
      </div>
      <button type="button" className="review-add-item" onClick={addItem}>
        <Plus size={14} /> Add food item
      </button>
      <div className="review-total"><span>Total</span><strong>≈{totalKcal} kcal</strong></div>
      <BalancePanel balance={balance} />
      <p className="help-note">After saving, this date’s nutrition balance will be {balance.points} / 11 XP.</p>
      {error && <p role="alert" className="form-error">{error}</p>}
      <Button disabled={busy || !state.draftMeal.length} onClick={() => {
        setBusy(true)
        void (async () => {
          try {
            const edited = Boolean(state.editingMealId)
            const { log, xpChange } = await saveMeal()
            navigate('/food/logged', { replace: true, state: { id: log.id, xpChange, edited } })
          } catch (e) {
            setError(e instanceof Error ? e.message : 'Could not save entry.')
            setBusy(false)
          }
        })()
      }}><Check size={18} />{state.editingMealId ? 'Save changes' : 'Confirm'}</Button>
    </AppShell>
  )
}

/**
 * The nutrition result panel from docs 3: the day's NUTRITION_BONUS from the
 * backend ledger (0–11 XP) and progress toward that day's targets. Opened from
 * the "Logged" screen with the meal's day in router state; defaults to today.
 */
export function PointsEarnedPage() {
  const { state } = useAppStore()
  const location = useLocation()
  const day = (location.state as { day?: string } | null)?.day ?? dateKey()
  // The backend rescores any day against the current target, so show that one.
  const balance = nutritionBalance(state.meals, day, state.targets)
  const earned = nutritionXp(state.ledger, day)
  return (
    <AppShell active="food">
      <PageHeader title="Nutrition XP" subtitle={day === dateKey() ? 'Nutrition progress today' : `Nutrition progress on ${day}`} back />
      <section className="panel">
        <Mascot expression="excited" size={70} />
        <div className="form-footer"><strong>Nutrition balance XP</strong><span className="pill">{earned} / 11 XP</span></div>
        <p className="help-note">XP follows how close the day’s totals are to your targets, not how many meals you log.</p>
      </section>
      <BalancePanel balance={{ ...balance, points: earned }} />
      <div className="two-actions">
        <Link className="button primary" to="/home">Done</Link>
        <Link className="button secondary" to="/food/history">View Nutrition</Link>
      </div>
    </AppShell>
  )
}

export function EditMealPage() {
  const navigate = useNavigate()
  const location = useLocation()
  const { state, setDraftMeal } = useAppStore()
  const itemId = (location.state as { itemId?: string } | null)?.itemId
  const item = state.draftMeal.find(i => i.id === itemId)
  // A new item has no numbers yet: show it blank, so it reads as "auto". A confirmed
  // 0 kcal item (water) keeps its 0.
  const initial = {
    kcal: item && !needsNutrition(item) ? String(item.calories) : '',
    proteinG: item?.proteinG != null ? String(item.proteinG) : '',
    carbsG: item?.carbsG != null ? String(item.carbsG) : '',
    fatG: item?.fatG != null ? String(item.fatG) : '',
  }
  const [name, setName] = useState(item?.name ?? '')
  const [amount, setAmount] = useState(item?.weightG != null ? String(item.weightG) : '')
  const [kcal, setKcal] = useState(initial.kcal)
  const [macros, setMacros] = useState({ proteinG: initial.proteinG, carbsG: initial.carbsG, fatG: initial.fatG })
  const [error, setError] = useState('')
  const [busy, setBusy] = useState(false)
  const [references, setReferences] = useState<FoodReferenceOption[]>(fallbackFoods)
  useEffect(() => {
    let active = true
    void fetchFoodReferences()
      .then(rows => { if (active) setReferences(rows) })
      .catch(() => {})
    return () => { active = false }
  }, [])

  if (!item) return <Navigate to="/food/review" replace />

  // Blank kcal works like the Log Food page: a food-list match is converted to
  // the grams, anything else is estimated by the AI. Changing only the grams of
  // an item rescales the numbers it already has.
  const resolve = async (trimmedName: string, weight: number): Promise<MealItem | string> => {
    if (kcal.trim() === '') {
      const ref = references.find(row => row.name.toLowerCase() === trimmedName.toLowerCase())
      if (ref) return portion({ ...item, foodId: ref.id, name: titleCase(ref.name), nutritionSource: 'DB' }, weight, references)
      const [estimated] = await estimateMealCalories([{ ...item, name: trimmedName, foodId: undefined, quantity: `${weight} g`, weightG: weight }])
      return { ...estimated, weightG: weight, quantity: `${weight} g`, nutritionSource: 'AI' }
    }
    const untouched = kcal === initial.kcal && macros.proteinG === initial.proteinG && macros.carbsG === initial.carbsG && macros.fatG === initial.fatG
    if (untouched && item.weightG && weight !== item.weightG) return { ...rescaleItem(item, weight), name: trimmedName }

    const kcalValue = Number(kcal)
    if (!Number.isFinite(kcalValue) || kcalValue < 0 || kcalValue > 20000) return 'Enter a valid calorie value, or leave it blank to work it out.'
    // Typed kcal needs all three macros, so a blank is asked for rather than saved as 0 g.
    if (Object.values(macros).some(raw => raw.trim() === '')) return 'Enter protein, carbs and fat. Use 0 if there is none.'
    const macroValues = Object.fromEntries(Object.entries(macros).map(([key, raw]) => [key, Number(raw)]))
    if (Object.values(macroValues).some(v => !Number.isFinite(v) || v < 0 || v > 5000)) return 'Enter protein, carbs and fat between 0 and 5000 g.'
    return { ...item, name: trimmedName, weightG: weight, quantity: `${weight} g`, calories: kcalValue, ...macroValues }
  }

  const confirm = async (e: FormEvent) => {
    e.preventDefault()
    setError('')
    const trimmedName = name.trim()
    const weight = Number(amount)
    if (!trimmedName) return setError('Give this item a name.')
    if (!Number.isFinite(weight) || weight <= 0 || weight > 20000) return setError('Enter a portion weight in grams.')
    setBusy(true)
    try {
      const next = await resolve(trimmedName, weight)
      if (typeof next === 'string') return setError(next)
      setDraftMeal(state.draftMeal.map(i => (i.id === item.id ? { ...next, id: item.id } : i)))
      navigate('/food/review')
    } catch (err) {
      setError(err instanceof Error ? err.message : 'Could not work out this food. Enter the kcal instead.')
    } finally {
      setBusy(false)
    }
  }

  return (
    <AppShell active="food">
      <PageHeader title={`Edit ${mealLabel(state.draftMealEventAt || new Date().toISOString()).toLowerCase()}`} subtitle="Update your meal details below" back />
      <form className="food-form" onSubmit={confirm}>
        <section className="panel" style={{ display: 'flex', flexDirection: 'column', gap: '1rem' }}>
          <Field label="Item" value={name} onChange={e => setName(e.target.value)} maxLength={150} required />
          <Field label="Amount (g)" type="number" min="0.01" max="20000" step="any" value={amount} onChange={e => setAmount(e.target.value)} required />
          <Field label="Kcal" type="number" min="0" max="20000" step="any" placeholder="auto" value={kcal} onChange={e => setKcal(e.target.value)} />
          <div className="split-fields" style={{ gridTemplateColumns: 'repeat(3, minmax(0, 1fr))' }}>
            {([['proteinG', 'Protein (g)'], ['carbsG', 'Carbs (g)'], ['fatG', 'Fat (g)']] as const).map(([key, label]) => (
              <Field key={key} label={label} type="number" min="0" max="5000" step="any" placeholder="auto" value={macros[key]} onChange={e => setMacros({ ...macros, [key]: e.target.value })} />
            ))}
          </div>
        </section>
        {error && <p role="alert" className="form-error">{error}</p>}
        <Button type="submit" disabled={busy}>{busy ? 'Working out nutrition…' : 'Confirm'}</Button>
      </form>
    </AppShell>
  )
}

export function MealLoggedPage() {
  const { state } = useAppStore()
  const location = useLocation()
  const saved = location.state as { id?: string; xpChange?: number | null; edited?: boolean } | null
  const meal = state.meals.find(m => m.id === saved?.id && !m.deletedAt)
  const totalKcal = meal ? meal.items.reduce((n, i) => n + (i.calories || 0), 0) : 0
  const itemsSummary = meal
    ? meal.items.length > 1 ? `${meal.items[0].name} + ${meal.items.length - 1} more` : meal.items[0]?.name
    : ''
  const macros = meal
    ? (['Protein', 'Carbs', 'Fat'] as const).filter(label => meal.items.some(i => ({
        Protein: i.proteinG, Carbs: i.carbsG, Fat: i.fatG,
      }[label]) != null))
    : []
  return (
    <AppShell active="food">
      <PageHeader title={meal ? (saved?.edited ? 'Record Updated' : 'Logged') : 'Food history'} />
      {meal && saved?.edited && saved.xpChange != null && (
        <p role="status" className="panel">Your XP has been adjusted by {signedXp(saved.xpChange)}.</p>
      )}
      {meal ? (
        <>
          {/* The dormant .logged-card CSS styles its direct <div>/<strong>/<small>
              children for a different layout (a split meta row, a 24px hero
              number) than this card needs, so only the card shell is reused —
              the content below is fresh markup and its own small class set. */}
          <section className="logged-card">
            <p className="logged-card-head">
              <span className="logged-card-dot" style={{ background: 'var(--coral)' }} />
              {mealLabel(meal.eventAt!)} · {totalKcal} kcal
            </p>
            <p className="logged-card-items">{itemsSummary}</p>
            {macros.length > 0 && (
              <>
                <p className="logged-card-macros">{macros.join(', ')}</p>
                <span className="logged-pill-row">
                  {macros.map(m => <span key={m} className={`logged-pill ${m.toLowerCase()}`}>{m}</span>)}
                </span>
              </>
            )}
          </section>
          {!saved?.edited && (
            <section className="panel" role="status">
              <p><strong>Food logged successfully.</strong></p>
              {!!saved?.xpChange && (
                <p>
                  <span className="pill">{signedXp(saved.xpChange)}</span>{' '}
                  {saved.xpChange > 0 ? 'You’re getting closer to today’s nutrition target.' : 'This day’s nutrition balance changed.'}
                </p>
              )}
            </section>
          )}
          {!saved?.edited && <InviteMatchPrompt type="FOOD" />}
          <section className="panel success-panel">
            <Mascot expression="excited" size={110} celebrate />
            <p>Great job logging your meal!</p>
            <Link className="button primary" to="/home">Done</Link>
            <Link className="text-link" to="/food/points" state={{ day: dateKey(eventOf(meal)) }}>View nutrition progress</Link>
            <Link className="text-link" to="/food/history">View food history</Link>
          </section>
        </>
      ) : (
        <EmptyState title="View your saved food entries"><Link to="/food/history">Open food history</Link></EmptyState>
      )}
    </AppShell>
  )
}
