import { useState } from 'react'
import { Link, useNavigate } from 'react-router-dom'
import { LogOut, Pencil } from 'lucide-react'
import { AppShell } from '../components/AppShell'
import { FriendsStrip } from '../components/Community'
import { AvatarPicker } from '../components/AvatarPicker'
import { ProfileForm } from '../components/ProfileForm'
import { Button, PageHeader, SummaryRow } from '../components/UI'
import { useAppStore } from '../store/AppStore'
import { GENDER_LABELS, GOAL_LABELS } from '../services/nutrition'
import { lifetimeXp } from '../services/businessRules'
export function ProfilePage() {
  const { state, signOut } = useAppStore()
  const navigate = useNavigate()
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState('')
  const total = lifetimeXp(state.ledger)
  const { profile, targets } = state

  const logOut = async () => {
    setBusy(true)
    try {
      await signOut()
      navigate('/login', { replace: true })
    } catch {
      setError('The server could not be reached. Your local session has been cleared.')
      setBusy(false)
    }
  }

  return (
    <AppShell active="profile">
      <PageHeader
        title="Your profile"
        subtitle="Your details and the targets calculated from them."
        action={<Link className="button secondary" to="/profile/edit"><Pencil size={17} />Edit profile</Link>}
      />
      <section className="profile-identity panel">
        <AvatarPicker seed={String(state.user?.id ?? profile.email)} name={profile.name} />
        <div>
          <h2>{profile.name}</h2>
          <p>{profile.email}</p>
        </div>
        <span className="pill">Level {state.level} · {total} XP</span>
      </section>
      <FriendsStrip />

      <div className="feature-grid two-col">
        <section className="panel">
          <h2>Nutrition targets</h2>
          <SummaryRow label="Daily calorie intake" value={`${targets?.dailyIntakeKcal.toLocaleString() ?? '—'} kcal`} />
          <SummaryRow label="Protein" value={`${targets?.proteinG ?? '—'} g`} />
          <SummaryRow label="Carbohydrates" value={`${targets?.carbsG ?? '—'} g`} />
          <SummaryRow label="Fat" value={`${targets?.fatG ?? '—'} g`} />
          <SummaryRow label="Weekly calorie burn" value={`${targets?.weeklyActivityKcal.toLocaleString() ?? '—'} kcal`} />
          <p className="help-note">Calculated from your goal, biological sex, date of birth, height and weight. Update your profile to recalculate.</p>
        </section>
        <section className="panel">
          <h2>Personal details</h2>
          <SummaryRow label="Username" value={profile.username || profile.email} />
          <SummaryRow label="Date of birth" value={profile.birthday} />
          <SummaryRow label="Biological sex" value={profile.gender ? GENDER_LABELS[profile.gender] : 'Not set'} />
          <SummaryRow label="Height" value={`${profile.height} cm`} />
          <SummaryRow label="Weight" value={`${profile.weight} kg`} />
          <SummaryRow label="Goal" value={GOAL_LABELS[profile.goal]} />
          <SummaryRow label="City" value={profile.location || 'Not set'} />
          <SummaryRow label="Mobile" value={profile.mobile || 'Not set'} />
        </section>
      </div>

      <section className="panel">
        <h2>Target history</h2>
        {state.targetHistory.length ? (
          <div className="table-scroll">
            <table>
              <thead>
                <tr><th>Calculated</th><th>Daily kcal</th><th>Protein</th><th>Carbs</th><th>Fat</th><th>Weekly burn</th></tr>
              </thead>
              <tbody>
                {[...state.targetHistory].reverse().map(t => (
                  <tr key={t.calculatedAt}>
                    <td>{new Date(t.calculatedAt).toLocaleString()}</td>
                    <td>{t.targets.dailyIntakeKcal}</td>
                    <td>{t.targets.proteinG} g</td>
                    <td>{t.targets.carbsG} g</td>
                    <td>{t.targets.fatG} g</td>
                    <td>{t.targets.weeklyActivityKcal} kcal</td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        ) : (
          <p className="muted">Your targets will appear here once your profile is saved.</p>
        )}
      </section>

      {error && <p className="form-error" role="alert">{error}</p>}
      <Button variant="secondary" wide={false} disabled={busy} onClick={() => void logOut()}><LogOut size={18} />Log out</Button>
    </AppShell>
  )
}

export function EditProfilePage() {
  return (
    <AppShell active="profile">
      <PageHeader title="Edit profile" subtitle="Preview your recalculated targets before saving." back />
      <ProfileForm />
    </AppShell>
  )
}
