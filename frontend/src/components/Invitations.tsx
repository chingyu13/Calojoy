import { useEffect, useRef, useState, type FormEvent } from 'react'
import { Link } from 'react-router-dom'
import { Button, Field, SelectField } from './UI'
import { invalidateCommunity, Modal, PersonAvatar, prettyActivity } from './Community'
import { useAppStore } from '../store/AppStore'
import { dateKey, shiftDay } from '../services/businessRules'
import { isServerLogId } from '../services/logApi'
import { communityApi, type Invitation, type Person } from '../services/communityApi'
import { compressPhoto } from '../services/photo'

/** Plans can be for today or up to three days ahead. */
const INVITE_DAYS = 3
const MAX_NOTE_WORDS = 30
const MAX_NOTE_LENGTH = 150

/** "today", "tomorrow", "on Thursday". */
export function planWhen(day: string) {
  const today = dateKey()
  if (day === today) return 'today'
  if (day === shiftDay(today, 1)) return 'tomorrow'
  return `on ${new Date(`${day}T12:00:00`).toLocaleDateString([], { weekday: 'long' })}`
}

/** "to eat beef noodles" / "for jogging". */
export function inviteWhat(invitation: Pick<Invitation, 'type' | 'title'>) {
  return invitation.type === 'FOOD' ? `to eat ${invitation.title}` : `for ${invitation.title}`
}

const countWords = (text: string) => (text.trim() ? text.trim().split(/\s+/).length : 0)
const noteError = (note: string) => (countWords(note) > MAX_NOTE_WORDS ? `Keep the message under ${MAX_NOTE_WORDS} words.` : '')

/** Optional short message that goes with each step. */
function NoteField({ label, value, onChange }: { label: string; value: string; onChange: (value: string) => void }) {
  return (
    <Field label={label} value={value} maxLength={MAX_NOTE_LENGTH} placeholder="Optional"
      hint={`${countWords(value)}/${MAX_NOTE_WORDS} words`} onChange={e => onChange(e.target.value)} />
  )
}

function Quote({ text }: { text: string | null }) {
  return text ? <p className="invite-quote">“{text}”</p> : null
}

/** Friends page: invite one friend to eat or do something together. */
export function InviteDialog({ friend, onClose, onSent }: { friend: Person; onClose: () => void; onSent: (message: string) => void }) {
  const today = dateKey()
  const [type, setType] = useState<Invitation['type']>('FOOD')
  const [title, setTitle] = useState('')
  const [planDate, setPlanDate] = useState(today)
  const [note, setNote] = useState('')
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState('')
  const submit = async (e: FormEvent) => {
    e.preventDefault()
    const invalid = noteError(note)
    if (invalid) return setError(invalid)
    setBusy(true)
    setError('')
    try {
      await communityApi.invite({ receiverId: friend.userId, type, title: title.trim(), planDate, note })
      onSent(`Invite sent to ${friend.name}.`)
    } catch (err) {
      setError(err instanceof Error ? err.message : 'Could not send the invite.')
      setBusy(false)
    }
  }
  return (
    <Modal label={`Invite ${friend.name}`} onClose={onClose}>
      <form className="invite-form" onSubmit={submit}>
        <h2>Invite {friend.name}</h2>
        <SelectField label="Together" value={type} onChange={e => setType(e.target.value as Invitation['type'])}>
          <option value="FOOD">Eat</option>
          <option value="ACTIVITY">Exercise</option>
        </SelectField>
        <Field label={type === 'FOOD' ? 'What to eat' : 'What to do'} value={title} required maxLength={40}
          placeholder={type === 'FOOD' ? 'beef noodles' : 'jogging'} onChange={e => setTitle(e.target.value)} />
        <SelectField label="When" value={planDate} onChange={e => setPlanDate(e.target.value)}>
          {Array.from({ length: INVITE_DAYS + 1 }, (_, i) => shiftDay(today, i)).map(day => (
            <option key={day} value={day}>{planWhen(day).replace(/^on /, '').replace(/^./, c => c.toUpperCase())}</option>
          ))}
        </SelectField>
        <NoteField label="Message" value={note} onChange={setNote} />
        {error && <p className="form-error" role="alert">{error}</p>}
        <div className="two-actions">
          <Button type="button" variant="secondary" disabled={busy} onClick={onClose}>Cancel</Button>
          <Button disabled={busy || !title.trim()}>{busy ? 'Sending…' : 'Send invite'}</Button>
        </div>
      </form>
    </Modal>
  )
}

/** Notifications: a friend's invite waiting for an answer. */
export function InviteRequestCard({ invitation, onDone }: { invitation: Invitation; onDone: () => Promise<unknown> }) {
  const [note, setNote] = useState('')
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState('')
  const reply = async (status: 'ACCEPTED' | 'REJECTED') => {
    const invalid = noteError(note)
    if (invalid) return setError(invalid)
    setBusy(true)
    setError('')
    try {
      await communityApi.replyInvite(invitation.id, status, note)
      await onDone()
    } catch (e) {
      setError(e instanceof Error ? e.message : 'Could not answer the invite.')
      setBusy(false)
    }
  }
  return (
    <section className="panel invite-card">
      <span className="friend-name">
        <PersonAvatar person={invitation.requester} size={40} />
        <span><strong>{invitation.requester.name}</strong> invites you {inviteWhat(invitation)} {planWhen(invitation.planDate)}!</span>
      </span>
      <Quote text={invitation.notes.invite} />
      <NoteField label="Reply" value={note} onChange={setNote} />
      {error && <p className="form-error" role="alert">{error}</p>}
      <div className="action-group">
        <Button wide={false} disabled={busy} onClick={() => void reply('ACCEPTED')}>Accept</Button>
        <Button wide={false} variant="secondary" disabled={busy} onClick={() => void reply('REJECTED')}>Decline</Button>
      </div>
    </section>
  )
}

/** Notifications: an accepted plan that either person can mark as done. */
export function PlanCard({ invitation, other, onDone }: { invitation: Invitation; other: Person; onDone: () => Promise<unknown> }) {
  const [completing, setCompleting] = useState(false)
  return (
    <section className="panel friend-row">
      <span className="friend-name">
        <PersonAvatar person={other} size={40} />
        <span><strong>{invitation.title}</strong> with {other.name} {planWhen(invitation.planDate)}</span>
      </span>
      <Button wide={false} onClick={() => setCompleting(true)}>I did it</Button>
      {completing && <CompleteDialog invitation={invitation} onClose={() => setCompleting(false)} onDone={onDone} />}
    </section>
  )
}

function CompleteDialog({ invitation, onClose, onDone }: { invitation: Invitation; onClose: () => void; onDone: () => Promise<unknown> }) {
  return (
    <Modal label={`Complete ${invitation.title}`} onClose={onClose}>
      <CompleteForm invitation={invitation} heading={`${invitation.title} done 🎉`} submitLabel="Done" cancelLabel="Cancel" onCancel={onClose} onDone={onDone} />
    </Modal>
  )
}

/**
 * Photo, optional activity log and a message for completing an invite. Used by
 * the "I did it" dialog and by the prompt after saving a food or activity log,
 * which pass the meal photo or the just-saved activity log in.
 */
function CompleteForm({ invitation, heading, submitLabel, cancelLabel, initialPhoto = null, savedActivityLogId, onCancel, onDone }: {
  invitation: Invitation
  heading: string
  submitLabel: string
  cancelLabel: string
  initialPhoto?: File | null
  savedActivityLogId?: string
  onCancel: () => void
  onDone: () => Promise<unknown>
}) {
  const { state } = useAppStore()
  const [photo, setPhoto] = useState<File | null>(initialPhoto)
  // The preview URL lives and dies with the effect, so StrictMode's remount gets a fresh one
  const [preview, setPreview] = useState('')
  useEffect(() => {
    if (!photo) return
    const url = URL.createObjectURL(photo)
    setPreview(url)
    return () => URL.revokeObjectURL(url)
  }, [photo])
  const fileRef = useRef<HTMLInputElement>(null)
  const [activityLogId, setActivityLogId] = useState(savedActivityLogId ?? '')
  const [note, setNote] = useState('')
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState('')
  const isActivity = invitation.type === 'ACTIVITY'
  // Logs since the invite was sent, newest first
  const since = dateKey(invitation.createdAt)
  const logs = state.activities
    .filter(a => isServerLogId(a.id) && !a.deletedAt && a.eventAt && dateKey(a.eventAt) >= since)
    .sort((x, y) => Date.parse(y.eventAt ?? '') - Date.parse(x.eventAt ?? ''))
  const submit = async (e: FormEvent) => {
    e.preventDefault()
    const invalid = noteError(note)
    if (invalid) return setError(invalid)
    setBusy(true)
    setError('')
    try {
      const form = new FormData()
      if (note.trim()) form.append('note', note)
      if (activityLogId) form.append('activityLogId', activityLogId)
      if (photo) form.append('photo', await compressPhoto(photo), 'photo.jpg')
      await communityApi.completeInvite(invitation.id, form)
      await onDone()
    } catch (err) {
      setError(err instanceof Error ? err.message : 'Could not save this.')
      setBusy(false)
    }
  }
  return (
    <form className="invite-form" onSubmit={submit}>
      <h2>{heading}</h2>
      <p>Your friend will see what you add here.</p>
      {preview && <img className="invite-photo" src={preview} alt="Selected photo" />}
      <label className={preview ? 'visually-hidden' : 'field'}>
        <span>Photo</span>
        {/* Cancelling the picker keeps the current photo */}
        <input ref={fileRef} type="file" accept="image/*" capture="environment"
          onChange={e => { const file = e.target.files?.[0]; if (file) setPhoto(file) }} />
      </label>
      {preview && <Button type="button" variant="secondary" wide={false} onClick={() => fileRef.current?.click()}>Change photo</Button>}
      {isActivity && !savedActivityLogId && (logs.length ? (
        <SelectField label="Your activity log" value={activityLogId} onChange={e => setActivityLogId(e.target.value)}>
          <option value="">None</option>
          {logs.map(a => (
            <option key={a.id} value={a.id}>
              {prettyActivity(a.type)} · {new Date(a.eventAt ?? '').toLocaleString([], { weekday: 'short', hour: '2-digit', minute: '2-digit' })}
            </option>
          ))}
        </SelectField>
      ) : <p className="help-note"><Link to="/activity/new">Log the activity</Link> first to share its details.</p>)}
      <NoteField label="Message" value={note} onChange={setNote} />
      {error && <p className="form-error" role="alert">{error}</p>}
      <div className="two-actions">
        <Button type="button" variant="secondary" disabled={busy} onClick={onCancel}>{cancelLabel}</Button>
        <Button disabled={busy}>{busy ? 'Sending…' : submitLabel}</Button>
      </div>
    </form>
  )
}

// The photo analysed on the Capture page, kept until that meal is saved
let mealPhoto: File | null = null
export function rememberMealPhoto(file: File | null) {
  mealPhoto = file
}

/**
 * After saving a food or activity log: if an accepted invite of the same kind
 * is for today (or yesterday), ask whether this was it and send it over.
 */
export function InviteMatchPrompt({ type, activityLogId }: { type: Invitation['type']; activityLogId?: string }) {
  const { state } = useAppStore()
  const me = state.user?.id
  // Read only: StrictMode renders twice on mount, so it is cleared after sending instead
  const photo = type === 'FOOD' ? mealPhoto : null
  const [matches, setMatches] = useState<Invitation[]>([])
  const [sent, setSent] = useState('')
  useEffect(() => {
    const today = dateKey()
    void communityApi.invitations()
      .then(rows => setMatches((rows ?? []).filter(i => i.type === type && i.status === 'ACCEPTED'
        && i.planDate <= today && i.planDate >= shiftDay(today, -1))))
      .catch(() => {})
  }, [type])
  const invitation = matches[0]
  if (sent) return <p role="status" className="panel">{sent}</p>
  if (!invitation) return null
  const friend = invitation.requester.userId === me ? invitation.receiver : invitation.requester
  const skip = () => setMatches(rest => rest.slice(1))
  return (
    <section className="panel invite-card">
      <span className="friend-name">
        <PersonAvatar person={friend} size={40} />
        <span>Is this the <strong>{invitation.title}</strong> {friend.userId === invitation.requester.userId ? `${friend.name} invited you to` : `you invited ${friend.name} to`}?</span>
      </span>
      <CompleteForm
        key={invitation.id}
        invitation={invitation}
        heading={`Send it to ${friend.name}`}
        submitLabel={`Send to ${friend.name}`}
        cancelLabel="Not this one"
        initialPhoto={photo}
        savedActivityLogId={activityLogId && isServerLogId(activityLogId) ? activityLogId : undefined}
        onCancel={skip}
        onDone={async () => {
          if (type === 'FOOD') mealPhoto = null
          invalidateCommunity()
          setSent(`Sent to ${friend.name} 🎉`)
        }}
      />
    </section>
  )
}

/** Shown when a "finished" notification is opened: photo, messages and activity details. */
export function InviteDetails({ invitation }: { invitation: Invitation }) {
  const activity = invitation.activity
  return (
    <div className="invite-details">
      {invitation.hasPhoto && <img className="invite-photo" src={communityApi.invitePhotoUrl(invitation.id)} alt={invitation.title} loading="lazy" />}
      {activity && (
        <p>
          <strong>{prettyActivity(activity.activityName)}</strong>
          {' · '}{activity.detail1Value} {activity.detail1Unit}
          {activity.detail2Value != null && activity.detail2Unit ? ` · ${activity.detail2Value} ${activity.detail2Unit}` : ''}
          {activity.caloriesBurned ? ` · ${Math.round(activity.caloriesBurned)} kcal` : ''}
        </p>
      )}
      {invitation.notes.invite && <p><small>{invitation.requester.name}:</small> “{invitation.notes.invite}”</p>}
      {invitation.notes.reply && <p><small>{invitation.receiver.name}:</small> “{invitation.notes.reply}”</p>}
    </div>
  )
}
