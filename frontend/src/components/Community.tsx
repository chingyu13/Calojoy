import { useCallback, useEffect, useRef, useState, type ReactNode } from 'react'
import { Check, ChevronRight, Flag } from 'lucide-react'
import { Link, useNavigate } from 'react-router-dom'
import { Creature } from './Creature'
import { CreatureAvatar } from './CreatureAvatar'
import { Button } from './UI'
import { useAppStore } from '../store/AppStore'
import { challengeProgress, challengeReward, dateKey, shiftDay } from '../services/businessRules'
import { communityApi, type FriendActivity, type Friendship, type Invitation, type Person, type Quest } from '../services/communityApi'
import type { StreakChallenge, XpTransaction } from '../types'

/** Friendships split the way the Friends page shows them. */
export function useFriendships() {
  const { state } = useAppStore()
  const me = state.user?.id
  const [links, setLinks] = useState<Friendship[]>([])
  const [loading, setLoading] = useState(true)
  const [error, setError] = useState('')

  const load = useCallback(async () => {
    setLoading(true)
    setError('')
    try {
      const data = await communityApi.friendships()
      if (!Array.isArray(data)) throw new Error('Friends could not be loaded. Please try again.')
      setLinks(data)
    } catch (e) {
      setError(e instanceof Error ? e.message : 'Friends could not be loaded.')
    } finally {
      setLoading(false)
    }
  }, [])

  useEffect(() => { void load() }, [load])

  const other = (f: Friendship): Person => (f.requester.userId === me ? f.receiver : f.requester)
  const pending = links.filter(f => f.status === 'PENDING')
  return {
    links,
    loading,
    error,
    load,
    other,
    friends: links.filter(f => f.status === 'ACCEPTED'),
    /** Requests I sent that are still waiting. */
    requested: pending.filter(f => f.requester.userId === me),
    /** Requests other people sent me. */
    invited: pending.filter(f => f.receiver.userId === me),
  }
}

export function PersonAvatar({ person, size = 44 }: { person: Person; size?: number }) {
  // Seeded by id alone, so a default face is the same here and on that person's own Profile.
  return <CreatureAvatar seed={String(person.userId)} avatar={person.avatar} size={size} alt={person.name} />
}

/** Profile card: a row of friend avatars that opens the full Friends page. */
export function FriendsStrip() {
  const { friends, invited, loading, other } = useFriendships()
  const shown = friends.slice(0, 8)
  return (
    <Link className="panel friends-strip" to="/profile/friends">
      <div className="section-title">
        <h2>Friends{friends.length ? ` · ${friends.length}` : ''}</h2>
        <span className="text-link">
          {invited.length > 0 && <span className="pill">{invited.length} invited</span>}
          <ChevronRight size={18} />
        </span>
      </div>
      {loading ? (
        <p className="muted" role="status">Loading friends…</p>
      ) : shown.length ? (
        <div className="avatar-row">
          {shown.map(f => <PersonAvatar key={f.id} person={other(f)} />)}
          {friends.length > shown.length && <span className="avatar avatar-more">+{friends.length - shown.length}</span>}
        </div>
      ) : (
        <p className="muted">No friends yet. Tap to add friends.</p>
      )}
    </Link>
  )
}

const SNOOZE_DAYS = [1, 2, 3]

/**
 * Streak challenges arrive as an offer rather than a page. While the user has
 * no ongoing challenge, the offer pops up on Home; "Not now" hides the popup
 * for a random 1–3 days. The Notifications page always lists it.
 */
export function useChallengeOffer() {
  const { state } = useAppStore()
  const key = `calojoy.challengeOfferAt.${state.user?.id ?? 'local'}`
  const eligible = state.status === 'ready' && !state.challenges.some(c => c.status === 'ongoing')
  const [nextAt, setNextAt] = useState(() => Number(localStorage.getItem(key)) || 0)
  const snooze = () => {
    const days = SNOOZE_DAYS[Math.floor(Math.random() * SNOOZE_DAYS.length)]
    const at = Date.now() + days * 86_400_000
    setNextAt(at)
    localStorage.setItem(key, String(at))
  }
  return { eligible, due: eligible && Date.now() >= nextAt, snooze }
}

/** Pick 10, 25 or 50 days and start. Used in the Home popup and on Notifications. */
export function ChallengeOffer({ onNotNow }: { onNotNow?: () => void }) {
  const { acceptChallenge } = useAppStore()
  const [selected, setSelected] = useState<10 | 25 | 50>(10)
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState('')
  const start = async () => {
    setBusy(true)
    setError('')
    try {
      await acceptChallenge(selected)
    } catch (e) {
      setError(e instanceof Error ? e.message : 'Could not start challenge.')
      setBusy(false)
    }
  }
  return (
    <div className="challenge-offer">
      <h2>Start a Streak Challenge?</h2>
      <p className="muted">Build a consistent logging habit: add food or activity every day, starting today.</p>
      <fieldset className="challenge-options">
        <legend className="visually-hidden">Challenge length</legend>
        {([10, 25, 50] as const).map(days => (
          <label key={days} className={`challenge-option ${selected === days ? 'selected' : ''}`}>
            <input type="radio" name="challenge" checked={selected === days} onChange={() => setSelected(days)} />
            <span>{days} <small>days</small></span>
            <strong>{challengeReward(days)} XP</strong>
          </label>
        ))}
      </fieldset>
      {error && <p className="form-error" role="alert">{error}</p>}
      <div className={onNotNow ? 'two-actions' : ''}>
        {onNotNow && <Button variant="secondary" disabled={busy} onClick={onNotNow}>Not now</Button>}
        <Button disabled={busy} onClick={() => void start()}>{busy ? 'Starting…' : 'Start challenge'}</Button>
      </div>
    </div>
  )
}

export function Modal({ label, onClose, children }: { label: string; onClose: () => void; children: ReactNode }) {
  const ref = useRef<HTMLDialogElement>(null)
  useEffect(() => { const dialog = ref.current; dialog?.showModal(); return () => dialog?.close() }, [])
  return <dialog className="confirm-dialog" ref={ref} aria-label={label} onCancel={onClose}>{children}</dialog>
}

/** The Home popup. Closing it any way other than starting counts as "Not now". */
export function ChallengeOfferDialog({ onClose }: { onClose: () => void }) {
  return <Modal label="Streak challenge offer" onClose={onClose}><ChallengeOffer onNotNow={onClose} /></Modal>
}

/** The newest finished challenge, until its result popup has been shown once. */
export function useChallengeResult() {
  const { state } = useAppStore()
  const key = `calojoy.challengeResultSeen.${state.user?.id ?? 'local'}`
  const last = state.challenges.filter(c => c.status !== 'ongoing').slice(-1)[0]
  const [seen, setSeen] = useState(() => localStorage.getItem(key) ?? '')
  const dismiss = () => {
    if (!last) return
    localStorage.setItem(key, last.id)
    setSeen(last.id)
  }
  return { result: last && last.id !== seen ? last : null, dismiss }
}

/** "Challenge Complete" or "Streak Ended", shown once on Home after a challenge finishes. */
export function ChallengeResultDialog({ challenge, onClose }: { challenge: StreakChallenge; onClose: () => void }) {
  const navigate = useNavigate()
  const completed = challenge.status === 'completed'
  return (
    <Modal label={completed ? 'Challenge complete' : 'Streak ended'} onClose={onClose}>
      <div className="challenge-result">
        <Creature expression={completed ? 'excited' : 'sad'} celebrate={completed} size={96} />
        <h2>{completed ? 'Challenge Complete 🎉' : 'Streak Ended'}</h2>
        <p>{completed
          ? `You completed a ${challenge.target}-day streak and earned ${challengeReward(challenge.target)} XP.`
          : `Your ${challenge.target}-day challenge ended at Day ${challengeProgress(challenge)}. You can start another one from Notifications.`}</p>
        {completed ? (
          <div className="two-actions">
            <Button variant="secondary" onClick={() => { onClose(); navigate('/ranking?view=xp') }}>View progress</Button>
            <Button onClick={onClose}>Done</Button>
          </div>
        ) : <Button onClick={onClose}>Close</Button>}
      </div>
    </Modal>
  )
}

export type FeedItem = {
  id: string
  at: string
  kind: 'xp' | 'friend' | 'challenge' | 'invite'
  title: string
  detail?: string
  person?: Person
  to?: string
  /** Challenge events only know the day, not the time. */
  allDay?: boolean
  /** A finished invite opens to show its photo and details. */
  invitation?: Invitation
}

const XP_SOURCES: Record<XpTransaction['sourceType'], string> = {
  FOOD: 'Food', FOOD_EDIT: 'Food adjustment', ACTIVITY: 'Activity', ACTIVITY_EDIT: 'Activity adjustment',
  NUTRITION_BONUS: 'Nutrition balance', SUGGESTION_BONUS: 'Suggestion bonus', STREAK_CHALLENGE_BONUS: 'Challenge completed',
}
const FEED_DAYS = 7
const CACHE_MS = 30_000

type CommunityData = { userId: number; at: number; links: Friendship[]; activity: FriendActivity[]; quests: Quest[]; invitations: Invitation[] }

// Shared between screens so the nav badge does not refetch on every page. Screens that
// load at the same moment (nav badge + Notifications) also share the request in flight.
let community: CommunityData | null = null
let loading: { userId: number; promise: Promise<CommunityData> } | null = null

/** Drop the cache after a change made outside the Notifications page. */
export function invalidateCommunity() {
  community = null
  loading = null
}

async function fetchCommunity(userId: number): Promise<CommunityData> {
  const [links, activity, quests, invitations] = await Promise.all([
    communityApi.friendships().catch(() => null),
    communityApi.friendActivity().catch(() => null),
    communityApi.quests().catch(() => null),
    communityApi.invitations().catch(() => null),
  ])
  return { userId, at: Date.now(), links: links ?? [], activity: activity ?? [], quests: quests ?? [], invitations: invitations ?? [] }
}

function loadCommunity(userId: number, force: boolean): Promise<CommunityData> {
  if (!force && community?.userId === userId && Date.now() - community.at < CACHE_MS) return Promise.resolve(community)
  if (!force && loading?.userId === userId) return loading.promise
  const request = {
    userId,
    promise: fetchCommunity(userId)
      .then(result => {
        // A newer load, an invalidation or an account switch makes this result stale.
        if (loading === request) community = result
        return result
      })
      .finally(() => {
        if (loading === request) loading = null
      }),
  }
  loading = request
  return request.promise
}

export function prettyActivity(name: string) {
  const text = name.replace(/_/g, ' ')
  return text.charAt(0).toUpperCase() + text.slice(1)
}

function challengeEvents(c: StreakChallenge): FeedItem[] {
  const to = '/ranking?view=xp'
  const events: FeedItem[] = [{ id: `cs-${c.id}`, at: `${c.startedAt}T00:00:00`, kind: 'challenge', title: `You started a ${c.target}-day challenge`, to, allDay: true }]
  if (c.status === 'completed' && c.completeAt) {
    events.push({ id: `cc-${c.id}`, at: `${c.completeAt}T23:59:00`, kind: 'challenge', title: `Challenge complete 🎉 +${challengeReward(c.target)} XP`, detail: `${c.target}-day streak`, to, allDay: true })
  }
  if (c.status === 'failed') {
    // The streak broke the day after the last logged day.
    const last = c.activeDates.slice().sort().slice(-1)[0]
    events.push({ id: `cf-${c.id}`, at: `${shiftDay(last ?? c.startedAt, 1)}T00:00:00`, kind: 'challenge', title: 'Your streak ended', detail: `${c.target}-day challenge ended at day ${challengeProgress(c)}`, to, allDay: true })
  }
  return events
}

/** What the other person did with an invite: replied to mine, or finished one we share. */
function inviteEvents(inv: Invitation, me: number | undefined): FeedItem[] {
  const events: FeedItem[] = []
  if (inv.requester.userId === me && inv.repliedAt) {
    events.push({
      id: `ir-${inv.id}`,
      at: inv.repliedAt,
      kind: 'invite',
      title: `${inv.receiver.name} ${inv.status === 'REJECTED' ? 'declined' : 'accepted'} your ${inv.title} invite!`,
      detail: inv.notes.reply ? `“${inv.notes.reply}”` : undefined,
      person: inv.receiver,
    })
  }
  if (inv.status === 'COMPLETED' && inv.completedAt && inv.completedBy !== me) {
    const by = inv.completedBy === inv.requester.userId ? inv.requester : inv.receiver
    events.push({
      id: `ic-${inv.id}`,
      at: inv.completedAt,
      kind: 'invite',
      title: `${by.name} finished ${inv.title}!`,
      detail: inv.notes.complete ? `“${inv.notes.complete}”` : undefined,
      person: by,
      invitation: inv,
    })
  }
  return events
}

/**
 * Everything the Notifications tab shows: things to act on (challenge offer,
 * friend invites) and a 7-day feed of XP, challenge events and friends' activities.
 */
export function useNotifications() {
  const { state } = useAppStore()
  const me = state.user?.id
  const [data, setData] = useState(() => (me != null && community?.userId === me ? community : null))
  const reload = useCallback(async (force = false) => {
    if (me != null) setData(await loadCommunity(me, force))
  }, [me])
  useEffect(() => { void reload() }, [reload])

  const seenKey = `calojoy.notificationsSeenAt.${me ?? 'local'}`
  const [seenAt, setSeenAt] = useState(() => Number(localStorage.getItem(seenKey)) || 0)
  const markSeen = useCallback(() => {
    const now = Date.now()
    localStorage.setItem(seenKey, String(now))
    setSeenAt(now)
  }, [seenKey])

  const since = Date.now() - FEED_DAYS * 86_400_000
  const invited = (data?.links ?? []).filter(f => f.status === 'PENDING' && f.receiver.userId === me)
  const today = dateKey()
  const invitations = data?.invitations ?? []
  // Invites to answer, until their day has passed
  const inviteRequests = invitations.filter(i => i.status === 'INVITED' && i.receiver.userId === me && i.planDate >= today)
  // Accepted plans can still be marked done the day after
  const plans = invitations.filter(i => i.status === 'ACCEPTED' && i.planDate >= shiftDay(today, -1))
  const offerAvailable = state.status === 'ready' && !state.challenges.some(c => c.status === 'ongoing')
  const items: FeedItem[] = [
    ...state.ledger
      .filter(t => t.points !== 0)
      .map(t => ({
        id: `xp-${t.id}`,
        at: t.createdAt,
        kind: 'xp' as const,
        title: t.points > 0 ? `You earned +${t.points} XP!` : `${t.points} XP adjustment`,
        detail: XP_SOURCES[t.sourceType],
        to: '/xp',
      })),
    ...(data?.activity ?? []).map(a => ({
      id: `fa-${a.activityLogId}`,
      at: a.createdAt,
      kind: 'friend' as const,
      title: `${a.friend.name} just did ${prettyActivity(a.activityName)}!`,
      detail: `${a.detail1Value} ${a.detail1Unit}${a.caloriesBurned ? ` · ${Math.round(a.caloriesBurned)} kcal` : ''}`,
      person: a.friend,
    })),
    ...state.challenges.flatMap(challengeEvents),
    ...invitations.flatMap(i => inviteEvents(i, me)),
  ]
    .filter(item => Date.parse(item.at) >= since)
    .sort((x, y) => Date.parse(y.at) - Date.parse(x.at))

  const unread = items.filter(item => Date.parse(item.at) > seenAt).length
  const quests = data?.quests ?? []
  return {
    items,
    invited,
    inviteRequests,
    plans,
    quests,
    offerAvailable,
    seenAt,
    markSeen,
    reload,
    other: (f: Friendship) => (f.requester.userId === me ? f.receiver : f.requester),
    badge: unread + invited.length + inviteRequests.length + quests.length + (offerAvailable ? 1 : 0),
  }
}

/** Progress through the ongoing streak challenge, one cell per day. */
export function ChallengeProgress() {
  const { state } = useAppStore()
  const ongoing = state.challenges.find(c => c.status === 'ongoing')
  if (!ongoing) return null
  const done = challengeProgress(ongoing)
  return (
    <section className="panel challenge-active">
      <div className="section-title"><span className="pill">🔥 {done} / {ongoing.target} days</span><Flag size={25} /></div>
      <p>Started {ongoing.startedAt} · Complete all days for {challengeReward(ongoing.target)} XP.</p>
      <progress aria-label="Consecutive challenge days" max={ongoing.target} value={done} />
      <div className="challenge-days" aria-label="Challenge calendar">
        {Array.from({ length: ongoing.target }, (_, i) => {
          const day = shiftDay(ongoing.startedAt, i)
          const active = ongoing.activeDates.includes(day)
          return <span key={day} className={active ? 'done' : day === dateKey() ? 'current' : ''} title={`${day}: ${active ? 'logged' : 'not logged'}`} aria-label={`${day}: ${active ? 'logged' : 'not logged'}`}>{active ? <Check size={16} /> : i + 1}</span>
        })}
      </div>
      <p className="help-note">{ongoing.activeDates.includes(dateKey()) ? 'Today is recorded. Come back tomorrow for your next day.' : 'Add food or activity today to keep your streak.'}</p>
    </section>
  )
}
