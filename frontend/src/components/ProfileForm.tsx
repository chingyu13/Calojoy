import { useEffect, useMemo, useState, type FormEvent } from 'react'
import { useNavigate } from 'react-router-dom'
import { Mascot } from './Mascot'
import { Button, Field, SelectField } from './UI'
import { InfoDialog } from './ProgressUI'
import { calculateTargets, GOAL_LABELS } from '../services/nutrition'
import { dateKey } from '../services/businessRules'
import { fetchLocations } from '../services/referenceApi'
import { fallbackLocations } from '../services/referenceFallbacks'
import { useAppStore } from '../store/AppStore'
import type { LocationOption, NutritionGoal, NutritionTargets } from '../types'

type Props = {
  onboarding?: boolean
  onSaved?: (targets: NutritionTargets) => void
}

export function ProfileForm({ onboarding = false, onSaved }: Props) {
  const { state, saveProfile, signOut } = useAppStore()
  const navigate = useNavigate()
  const [profile, setProfile] = useState({ ...state.profile })
  const [locations, setLocations] = useState<LocationOption[]>(fallbackLocations)
  const [catalogNotice, setCatalogNotice] = useState('')
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState('')
  const [notice, setNotice] = useState('')
  const [targetsUpdated, setTargetsUpdated] = useState(false)
  const targets = calculateTargets(profile)
  const countries = useMemo(() => [...new Set(locations.map(row => row.country))].sort(), [locations])
  const cities = useMemo(
    () => locations.filter(row => !profile.country || row.country === profile.country),
    [locations, profile.country],
  )

  useEffect(() => {
    let active = true
    void fetchLocations()
      .then(rows => {
        if (!active) return
        setLocations(rows)
        setCatalogNotice('')
        setProfile(current => {
          if (current.cityId) return current
          const match = rows.find(row => row.city.toLowerCase() === current.location?.toLowerCase())
          return match
            ? { ...current, cityId: match.cityId, location: match.city, country: match.country, timezone: match.timezone }
            : current
        })
      })
      .catch(() => {
        if (active) setCatalogNotice('Using the built-in city list while the server catalogue is unavailable.')
      })
    return () => { active = false }
  }, [])

  useEffect(() => {
    if (profile.cityId || profile.location) return
    const localZone = Intl.DateTimeFormat().resolvedOptions().timeZone
    const suggested = locations.find(row => row.timezone === localZone) ?? locations[0]
    if (suggested) {
      setProfile(current => ({
        ...current,
        cityId: suggested.cityId,
        location: suggested.city,
        country: suggested.country,
        timezone: suggested.timezone,
      }))
    }
  }, [locations, profile.cityId, profile.location])

  // These are the inputs the backend recalculates targets from (docs 1).
  const saved = state.profile
  const targetInputsChanged = profile.goal !== saved.goal || profile.gender !== saved.gender || profile.birthday !== saved.birthday
    || profile.height !== saved.height || profile.weight !== saved.weight

  const submit = async (event: FormEvent) => {
    event.preventDefault()
    if (!profile.cityId) {
      setError('Choose a city from the list.')
      return
    }
    if (!profile.gender) {
      setError('Choose biological sex for nutrition calculation.')
      return
    }
    setBusy(true)
    setError('')
    setNotice('')
    try {
      await saveProfile(profile)
      const nextTargets = calculateTargets(profile)
      if (onboarding && onSaved && nextTargets) {
        onSaved(nextTargets)
        return
      }
      if (onboarding) navigate('/home', { replace: true })
      else if (targetInputsChanged) setTargetsUpdated(true)
      else setNotice('Profile updated.')
    } catch (saveError) {
      setError(saveError instanceof Error ? saveError.message : 'Your profile could not be saved.')
    } finally {
      setBusy(false)
    }
  }

  return (
    <form className={`about-form ${onboarding ? 'about-form-onboarding' : ''}`} onSubmit={submit}>
      {onboarding && (
        <div className="about-intro">
          <Mascot expression="curious" size={64} watch />
          <div>
            <h1>About you</h1>
            <p>Required for your first plan. Optional extras stay on this screen.</p>
          </div>
          <button type="button" className="text-link" onClick={() => void signOut().finally(() => navigate('/login', { replace: true }))}>Log out</button>
        </div>
      )}

      <section className="about-stack">
        <Field label="Name" required maxLength={100} autoComplete="name" value={profile.name} onChange={event => setProfile({ ...profile, name: event.target.value })} />
        {!onboarding && (
          <>
            <Field label="Email" type="email" value={profile.email} readOnly />
            <Field
              label="Username (optional)"
              maxLength={25}
              autoComplete="username"
              placeholder={profile.email}
              hint="Leave blank to use your email."
              value={profile.username || ''}
              onChange={event => setProfile({ ...profile, username: event.target.value })}
            />
          </>
        )}
        <Field
          label="Mobile (optional)"
          type="tel"
          autoComplete="tel"
          maxLength={30}
          value={profile.mobile || ''}
          onChange={event => setProfile({ ...profile, mobile: event.target.value })}
        />

        <div className="sex-field">
          <span className="sex-label">Biological sex</span>
          <div className="sex-opts" role="group" aria-label="Biological sex">
            {([['FEMALE', 'Female'], ['MALE', 'Male']] as const).map(([value, label]) => (
              <button
                key={value}
                type="button"
                className={`sex-chip ${profile.gender === value ? 'active' : ''}`}
                aria-pressed={profile.gender === value}
                onClick={() => setProfile({ ...profile, gender: value })}
              >
                {label}
              </button>
            ))}
          </div>
        </div>

        <Field label="Date of birth" type="date" required max={dateKey()} value={profile.birthday} onChange={event => setProfile({ ...profile, birthday: event.target.value })} />

        <div className="split-fields">
          <Field label="Height (cm)" type="number" required min="1" max="250" step="any" value={profile.height || ''} onChange={event => setProfile({ ...profile, height: Number(event.target.value) })} />
          <Field label="Weight (kg)" type="number" required min="1" max="250" step="any" value={profile.weight || ''} onChange={event => setProfile({ ...profile, weight: Number(event.target.value) })} />
        </div>

        <SelectField
          label="Goal"
          required
          hint="Sets how your calorie, macro and activity targets are calculated."
          value={profile.goal}
          onChange={event => setProfile({ ...profile, goal: event.target.value as NutritionGoal })}
        >
          {Object.entries(GOAL_LABELS).map(([value, label]) => <option key={value} value={value}>{label}</option>)}
        </SelectField>

        <div className="split-fields">
          <SelectField
            label="Country"
            required
            value={profile.country || ''}
            onChange={event => {
              const country = event.target.value
              const firstCity = locations.find(row => row.country === country)
              setProfile({
                ...profile,
                country,
                cityId: firstCity?.cityId,
                location: firstCity?.city || '',
                timezone: firstCity?.timezone || profile.timezone,
              })
            }}
          >
            <option value="" disabled>Country</option>
            {countries.map(country => <option key={country} value={country}>{country}</option>)}
          </SelectField>
          <SelectField
            label="City"
            required
            value={profile.cityId ?? ''}
            hint={catalogNotice || undefined}
            onChange={event => {
              const location = locations.find(row => row.cityId === Number(event.target.value))
              if (location) setProfile({ ...profile, cityId: location.cityId, location: location.city, country: location.country, timezone: location.timezone })
            }}
          >
            <option value="" disabled>City</option>
            {cities.map(location => <option key={location.cityId} value={location.cityId}>{location.city}</option>)}
          </SelectField>
        </div>


        {!onboarding && targets && (
          <section className="panel target-preview compact-preview">
            <p className="eyebrow">Preview</p>
            <p className="balance-value">{targets.dailyIntakeKcal.toLocaleString()} <small>kcal / day</small></p>
          </section>
        )}
      </section>

      {error && <p className="form-error" role="alert">{error}</p>}
      {notice && <p className="status-good" role="status">{notice}</p>}
      {busy && !onboarding && targetInputsChanged && <p className="muted" role="status">Updating your recommended targets...</p>}
      {targetsUpdated && (
        <InfoDialog
          title="Targets Updated"
          onClose={() => setTargetsUpdated(false)}
          actions={<button type="button" className="button primary" onClick={() => navigate('/profile', { replace: true })}>View New Targets</button>}
        >
          Your recommended nutrition and activity targets have been recalculated based on your updated profile.
        </InfoDialog>
      )}
      <Button type="submit" disabled={busy || !targets || !profile.cityId || !profile.gender}>
        {busy ? (onboarding ? 'Calculating…' : 'Saving…') : onboarding ? 'Continue' : 'Save profile'}
      </Button>
      {!onboarding && <Button variant="ghost" type="button" onClick={() => navigate('/profile')}>Cancel</Button>}
    </form>
  )
}
