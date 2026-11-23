import { useState } from 'react'
import { Navigate, useNavigate } from 'react-router-dom'
import { AppShell } from '../components/AppShell'
import { CalojoyLogo } from '../components/CalojoyLogo'
import { ProfileForm } from '../components/ProfileForm'
import { Button, SelectField, SummaryRow } from '../components/UI'
import { calculateTargets, GOAL_LABELS } from '../services/nutrition'
import { useAppStore } from '../store/AppStore'
import type { NutritionGoal } from '../types'

type Step = 'form' | 'calculating' | 'plan'

export function InitialPlanPage() {
  const navigate = useNavigate()
  const { state, saveProfile } = useAppStore()
  const [step, setStep] = useState<Step>('form')
  // Someone who already has a profile (e.g. after a failed reload) goes home, not through setup again.
  const [hadProfile] = useState(state.onboarded)
  // null until the user picks a goal here; until then show the goal saved with the profile.
  const [picked, setPicked] = useState<NutritionGoal | null>(null)
  const goal = picked ?? state.profile.goal
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState('')
  // Same formula as the backend, so switching goals previews instantly; it is saved on continue.
  const targets = calculateTargets({ ...state.profile, goal })

  const handleSaved = () => {
    setStep('calculating')
    window.setTimeout(() => setStep('plan'), 1400)
  }

  const finish = async () => {
    setBusy(true)
    setError('')
    try {
      if (goal !== state.profile.goal) await saveProfile({ goal })
      navigate('/home', { replace: true })
    } catch (saveError) {
      setError(saveError instanceof Error ? saveError.message : 'Your goal could not be saved.')
      setBusy(false)
    }
  }

  if (hadProfile) return <Navigate to="/home" replace />

  if (step === 'calculating') {
    return (
      <AppShell className="onboarding-shell plan-loading-shell">
        <div className="plan-loading">
          <CalojoyLogo animate size="lg" />
          <h1>Building your plan</h1>
          <p>Calculating your recommended targets…</p>
        </div>
      </AppShell>
    )
  }

  if (step === 'plan' && targets) {
    return (
      <AppShell className="onboarding-shell plan-ready-shell">
        <div className="plan-ready">
          <p className="eyebrow">You’re set</p>
          <h1>Your starting plan</h1>
          <p className="muted">Calculated from your profile and goal. These update when goal, sex, birthday, height or weight change.</p>
          <SelectField
            label="Goal"
            value={goal}
            disabled={busy}
            onChange={event => setPicked(event.target.value as NutritionGoal)}
          >
            {Object.entries(GOAL_LABELS).map(([value, label]) => <option key={value} value={value}>{label}</option>)}
          </SelectField>
          <section className="plan-card">
            <SummaryRow label="Daily calorie intake" value={`${targets.dailyIntakeKcal.toLocaleString()} kcal`} strong />
            <SummaryRow label="Protein" value={`${targets.proteinG} g`} />
            <SummaryRow label="Carbohydrates" value={`${targets.carbsG} g`} />
            <SummaryRow label="Fat" value={`${targets.fatG} g`} />
            <SummaryRow label="Weekly activity burn" value={`${targets.weeklyActivityKcal.toLocaleString()} kcal`} />
          </section>
          {error && <p className="form-error" role="alert">{error}</p>}
          <Button disabled={busy} onClick={finish}>{busy ? 'Saving…' : 'Continue to Home'}</Button>
        </div>
      </AppShell>
    )
  }

  return (
    <AppShell className="onboarding-shell about-shell">
      <ProfileForm onboarding onSaved={handleSaved} />
    </AppShell>
  )
}
