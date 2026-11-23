import { useEffect, useState, type FormEvent } from 'react'
import { Flag, Footprints, Mail, Trophy, Zap } from 'lucide-react'
import { Link, useLocation, useSearchParams } from 'react-router-dom'
import { AppShell } from '../components/AppShell'
import { ChallengeOffer, ChallengeProgress, PersonAvatar, useFriendships, useNotifications } from '../components/Community'
import { EmptyState } from '../components/ProgressUI'
import { InviteDetails, InviteDialog, InviteRequestCard, PlanCard } from '../components/Invitations'
import { CreatureRing } from '../components/CreatureRing'
import { Button, Field, PageHeader, SelectField } from '../components/UI'
import { useAppStore } from '../store/AppStore'
import { challengeProgress, challengeReward, competitionRanks, lifetimeXp, XP_PER_LEVEL, round, shiftDay, weekStart, weeklyXp } from '../services/businessRules'
import { communityApi, type Person, type WeeklyGroup } from '../services/communityApi'
import type { XpTransaction } from '../types'

/** The user's creature in its level ring; celebrates after a level-up. */
function LevelCreature({ level, fraction }: { level: number; fraction: number }) {
  const { state } = useAppStore()
  const location = useLocation()
  const key = `calojoy.seenLevel.${state.user?.id ?? 'local'}`
  const [levelledUp] = useState(() => {
    if ((location.state as { celebrate?: boolean } | null)?.celebrate) return true
    const seen = localStorage.getItem(key)
    return seen != null && level > Number(seen)
  })
  const [celebrating, setCelebrating] = useState(levelledUp)
  useEffect(() => {
    if (!celebrating) return
    const timer = window.setTimeout(() => setCelebrating(false), 2600)
    return () => window.clearTimeout(timer)
  }, [celebrating])
  return <CreatureRing fraction={fraction} size={150} expression="proud" celebrate={celebrating} label="Progress to next level" className="progress-creature" />
}

export function XpPage(){
  const {state}=useAppStore();const [filter,setFilter]=useState('all');const [day,setDay]=useState('');const [limit,setLimit]=useState(30)
  const labels:Record<XpTransaction['sourceType'],string>={FOOD:'Food',FOOD_EDIT:'Food adjustment',ACTIVITY:'Activity',ACTIVITY_EDIT:'Activity adjustment',NUTRITION_BONUS:'Nutrition balance',SUGGESTION_BONUS:'Suggestion bonus',STREAK_CHALLENGE_BONUS:'Challenge completed'}
  const transactions=[...state.ledger].filter(t=>(!day||t.eventDate===day)&&(filter==='all'||(filter==='activity'?t.sourceType==='ACTIVITY'||t.sourceType==='ACTIVITY_EDIT':filter==='nutrition'?t.sourceType==='NUTRITION_BONUS':t.sourceType==='STREAK_CHALLENGE_BONUS'))).sort((a,b)=>b.createdAt.localeCompare(a.createdAt))
  return <AppShell active="ranking"><PageHeader title="XP history" subtitle={`${lifetimeXp(state.ledger)} lifetime XP · Level ${state.level}`} back/><section className="panel"><div className="history-toolbar"><SelectField label="Source" value={filter} onChange={e=>{setFilter(e.target.value);setLimit(30)}}><option value="all">All sources</option><option value="nutrition">Nutrition balance</option><option value="activity">Activity</option><option value="challenge">Challenges</option></SelectField><Field label="Event date" type="date" value={day} onChange={e=>{setDay(e.target.value);setLimit(30)}}/><button className="text-link" onClick={()=>{setDay('');setFilter('all')}}>Clear filters</button></div><p className="muted">Adjustments can add or remove points. Event date decides the competition week; recorded time shows when the change happened.</p>{transactions.length?<><div className="table-scroll"><table><thead><tr><th>Source</th><th>Event date</th><th>Recorded</th><th className="number-cell">XP</th></tr></thead><tbody>{transactions.slice(0,limit).map(t=><tr key={t.id}><td>{labels[t.sourceType]}{t.sourceType==='STREAK_CHALLENGE_BONUS'&&<small>Excluded from weekly ranking</small>}</td><td>{t.eventDate}</td><td>{new Date(t.createdAt).toLocaleString()}</td><td className={`number-cell ${t.points<0?'negative':'status-good'}`}>{t.points>0?'+':''}{t.points}</td></tr>)}</tbody></table></div>{transactions.length>limit&&<Button variant="secondary" onClick={()=>setLimit(limit+30)}>Show more</Button>}</>:<EmptyState title="No XP transactions here">Nutrition balance, activities, challenge rewards and their adjustments will appear here.</EmptyState>}</section></AppShell>
}
function MyXp() {
  const { state } = useAppStore()
  const total = lifetimeXp(state.ledger)
  const level = state.level
  const finished = state.challenges.filter(c => c.status !== 'ongoing').slice().reverse()
  return (
    <>
      <section className="progress-hero">
        <div>
          <p className="eyebrow">Every bit adds up</p>
          <h2>Level {level}</h2>
          <p>{total} lifetime XP · {round(Math.max(0, level * XP_PER_LEVEL - total))} XP to your next level</p>
        </div>
        <LevelCreature level={level} fraction={(Math.max(0, total) % XP_PER_LEVEL) / XP_PER_LEVEL} />
      </section>
      <ChallengeProgress />
      <section className="panel">
        <div className="section-title"><h2>Where your XP comes from</h2><Link className="text-link" to="/xp">View history</Link></div>
        <div className="rule-grid">
          <div><strong>Up to 11 XP / day</strong><p>5 for calories in range, plus 2 each for protein, carbohydrates and fat.</p></div>
          <div><strong>Up to 60 XP / day</strong><p>Activities earn points in their configured units, within each activity’s limit.</p></div>
          <div><strong>15, 40 or 100 XP</strong><p>Complete a 10, 25 or 50-day challenge. These rewards count toward your level.</p></div>
        </div>
      </section>
      {finished.length > 0 && (
        <section className="panel">
          <h2>Previous challenges</h2>
          {finished.map(c => (
            <div className="stat-line" key={c.id}>
              <div><strong>{c.target}-day challenge</strong><small>Started {c.startedAt}{c.completeAt && ` · Completed ${c.completeAt}`}</small></div>
              <span className="pill">{c.status === 'completed' ? `Completed · +${challengeReward(c.target)} XP` : `Failed at day ${challengeProgress(c)}`}</span>
            </div>
          ))}
        </section>
      )}
    </>
  )
}

// Shown until the Monday batch puts the user in a group; the ring fills as Monday gets closer.
function GroupWaiting() {
  const days = Math.max(1, Math.ceil((Date.parse(`${shiftDay(weekStart(), 7)}T00:00:00`) - Date.now()) / 86_400_000))
  return (
    <div className="group-waiting">
      <CreatureRing fraction={1 - days / 7} size={150} expression="curious" spin label="Time until new groups" />
      <h3>You're not in a group yet</h3>
      <p>New groups start Monday, {days === 1 ? 'tomorrow' : `in ${days} days`}! Keep logging so you start strong.</p>
    </div>
  )
}

/** Weekly ranking when the user is in a group this week; otherwise their own XP progress. */
export function RankingPage() {
  const { state } = useAppStore()
  const [group, setGroup] = useState<WeeklyGroup | null>(null)
  const [loading, setLoading] = useState(true)
  const [error, setError] = useState('')
  const [params] = useSearchParams()
  const [view, setView] = useState<'ranking' | 'xp' | null>(params.get('view') === 'xp' ? 'xp' : null)
  const load = async () => {
    setLoading(true)
    setError('')
    try {
      const result = await communityApi.group()
      setGroup(result)
      setView(v => v ?? (result?.members.length ? 'ranking' : 'xp'))
    } catch (e) {
      setError(e instanceof Error ? e.message : 'Ranking could not be loaded.')
      setView(v => v ?? 'ranking')
    } finally {
      setLoading(false)
    }
  }
  useEffect(() => { void load() }, [])
  const tabs = [['ranking', 'Weekly ranking'], ['xp', 'My XP']] as const
  return (
    <AppShell active="ranking">
      <PageHeader title={view === 'xp' ? 'Your progress' : 'Weekly ranking'} subtitle={view === 'xp' ? 'Build balance, stay consistent.' : 'A fresh group. A fresh week of progress.'} />
      <div className="section-tabs" role="tablist" aria-label="Ranking views">
        {tabs.map(([id, label]) => (
          <button key={id} type="button" role="tab" aria-selected={view === id} className={view === id ? 'active' : ''} onClick={() => setView(id)}>{label}</button>
        ))}
      </div>
      {view === null ? <p role="status">Loading…</p> : view === 'xp' ? <MyXp /> : (
        <>
          <section className="activity-banner"><div><p className="eyebrow">Your eligible XP this week</p><h2>{weeklyXp(state.ledger, weekStart())} <span>XP</span></h2><p>{weekStart()} – {shiftDay(weekStart(), 6)}</p></div><Trophy size={48} /></section>
          <section className="panel">
            <h2>{group ? `Group ${group.groupId}` : 'Your weekly group'}</h2>
            {group && <p>Week starting {group.weekStartAt.slice(0, 10)}</p>}
            {loading ? <p role="status">Loading your weekly group…</p> : error ? <div role="alert"><p>{error}</p><Button variant="secondary" wide={false} onClick={() => void load()}>Try again</Button></div> : group && group.members.length ? (
              <div className="table-scroll"><table><thead><tr><th>Rank</th><th>Member</th><th className="number-cell">Level</th><th className="number-cell">Weekly XP</th></tr></thead><tbody>{competitionRanks(group.members).map(m => <tr key={m.userId} className={m.userId === state.user?.id ? 'you-row' : ''}><td>{m.rank}</td><td><span className="member-name"><PersonAvatar person={m.userId === state.user?.id ? { ...m, avatar: state.profile.avatar } : m} size={28} />{m.name}{m.userId === state.user?.id ? ' (you)' : ''}</span></td><td className="number-cell">{m.level}</td><td className="number-cell">{m.points}</td></tr>)}</tbody></table></div>
            ) : <GroupWaiting />}
          </section>
          <section className="panel"><h2>What counts this week</h2><p>Weekly ranking uses XP on the date food or activity happened. Nutrition-balance XP counts; challenge-completion rewards do not.</p><p>Equal XP shares the same rank: 1, 1, 3. There is no active-day tie-break or additional ranking reward.</p><p>Groups are assigned once a week, with a preference for accepted friends and fewer repeated groups.</p></section>
        </>
      )}
    </AppShell>
  )
}

/** Opened from the Friends card on Profile. */
export function FriendsPage() {
  const { state } = useAppStore()
  const { links, loading, error, load, other, friends, requested, invited } = useFriendships()
  const [tab, setTab] = useState<'friends' | 'requested' | 'invited'>('friends')
  const [people, setPeople] = useState<Person[]>([])
  const [query, setQuery] = useState('')
  const [busy, setBusy] = useState(false)
  const [actionError, setActionError] = useState('')
  const [message, setMessage] = useState('')
  const [searched, setSearched] = useState(false)
  const [inviting, setInviting] = useState<Person | null>(null)

  const search = async (e: FormEvent) => {
    e.preventDefault()
    setBusy(true)
    setActionError('')
    try {
      const results = await communityApi.search(query.trim())
      setPeople((results ?? []).filter(p => p.userId !== state.user?.id))
      setSearched(true)
    } catch (e) {
      setActionError(e instanceof Error ? e.message : 'Search failed.')
    } finally {
      setBusy(false)
    }
  }
  const act = async (run: () => Promise<unknown>, done: string) => {
    setBusy(true)
    setActionError('')
    try {
      await run()
      setMessage(done)
      await load()
    } catch (e) {
      setActionError(e instanceof Error ? e.message : 'That did not work. Try again.')
    } finally {
      setBusy(false)
    }
  }
  const relationship = (p: Person) => links.find(f => other(f).userId === p.userId && f.status !== 'REJECTED')
  const lists = { friends, requested, invited }
  const list = lists[tab]
  const empty = { friends: 'No friends yet. Search below to add some.', requested: 'No requests waiting on others.', invited: 'No one has invited you yet.' }

  return (
    <AppShell active="profile">
      <PageHeader title="Friends" subtitle="A little encouragement goes a long way." back />
      {(error || actionError) && <p className="form-error" role="alert">{error || actionError}{error && <button className="text-link" onClick={() => void load()}>Retry</button>}</p>}
      {message && <p role="status" className="help-note">{message}</p>}
      <div className="section-tabs" role="tablist" aria-label="Friend lists">
        {(['friends', 'requested', 'invited'] as const).map(id => (
          <button key={id} type="button" role="tab" aria-selected={tab === id} className={tab === id ? 'active' : ''} onClick={() => setTab(id)}>
            {id[0].toUpperCase() + id.slice(1)}{lists[id].length ? ` · ${lists[id].length}` : ''}
          </button>
        ))}
      </div>
      <section className="panel">
        {loading ? <p role="status">Loading friends…</p> : list.length ? list.map(f => (
          <div className="friend-row" key={f.id}>
            <span className="friend-name"><PersonAvatar person={other(f)} size={40} /><strong>{other(f).name}</strong></span>
            {tab === 'invited' ? (
              <div className="action-group">
                <Button wide={false} disabled={busy} onClick={() => void act(() => communityApi.respond(f.id, 'ACCEPTED'), 'Friend request accepted.')}>Accept</Button>
                <Button wide={false} variant="secondary" disabled={busy} onClick={() => void act(() => communityApi.respond(f.id, 'REJECTED'), 'Friend request declined.')}>Decline</Button>
              </div>
            ) : tab === 'friends' ? <Button wide={false} variant="secondary" onClick={() => { setMessage(''); setInviting(other(f)) }}>Invite</Button>
              : <span className="pill">Pending</span>}
          </div>
        )) : <p className="muted">{empty[tab]}</p>}
      </section>
      <section className="panel">
        <h2>Add friends</h2>
        <form className="search-form" onSubmit={search}>
          <Field label="Search members" value={query} required minLength={2} placeholder="Name or email" onChange={e => setQuery(e.target.value)} />
          <Button wide={false} disabled={busy || loading || query.trim().length < 2}>{busy ? 'Searching…' : 'Search'}</Button>
        </form>
        {searched && !people.length && <EmptyState title="No members found">Try another name or email.</EmptyState>}
        {people.map(p => {
          const r = relationship(p)
          return (
            <div className="friend-row" key={p.userId}>
              <span className="friend-name"><PersonAvatar person={p} size={40} /><strong>{p.name}</strong></span>
              {r ? <span className="pill">{r.status === 'ACCEPTED' ? 'Friends' : r.receiver.userId === state.user?.id ? 'Invited you' : 'Requested'}</span>
                : <Button wide={false} disabled={busy} onClick={() => void act(() => communityApi.request(p.userId), 'Friend request sent.')}>Add friend</Button>}
            </div>
          )
        })}
      </section>
      {inviting && <InviteDialog friend={inviting} onClose={() => setInviting(null)} onSent={done => { setInviting(null); setMessage(done) }} />}
      <p className="help-note">Accepted friendships increase the chance of joining the same weekly group. Being grouped together is not guaranteed.</p>
    </AppShell>
  )
}

/** Things to act on (challenge offer, friend invites) and a 7-day feed. */
export function NotificationsPage() {
  const { refresh, state } = useAppStore()
  const { items, invited, inviteRequests, plans, quests, offerAvailable, seenAt, markSeen, reload, other } = useNotifications()
  const [busy, setBusy] = useState(false)
  const [questError, setQuestError] = useState('')
  // Highlight what was new on arrival, then count it as seen.
  const [lastSeen] = useState(seenAt)
  useEffect(() => { markSeen() }, [markSeen])
  const respond = async (id: string, status: 'ACCEPTED' | 'REJECTED') => {
    setBusy(true)
    try { await communityApi.respond(id, status); await reload(true) } finally { setBusy(false) }
  }
  const claim = async (id: number) => {
    setBusy(true)
    setQuestError('')
    try {
      await communityApi.claimQuest(id)
      await Promise.all([reload(true), refresh()])
    } catch (e) {
      setQuestError(e instanceof Error ? e.message : 'Could not claim that quest.')
    } finally {
      setBusy(false)
    }
  }
  const icons = { xp: Zap, friend: Footprints, challenge: Flag, invite: Mail }
  const planPartner = (i: (typeof plans)[number]) => (i.requester.userId === state.user?.id ? i.receiver : i.requester)
  return (
    <AppShell active="notifications">
      <PageHeader title="Notifications" subtitle="Challenges, friends and XP from the last 7 days." />
      {quests.map(q => (
        <section className="panel quest-card" key={q.id}>
          <span><strong>{q.action === 'OPEN_APP' ? 'Open Calojoy now' : 'Walk for 30 minutes'}, get +{q.points} XP!</strong>
            <small className="muted"> Ends {new Date(q.expiresAt).toLocaleTimeString([], { hour: '2-digit', minute: '2-digit' })}{q.action === 'WALK_30_MIN' ? ' · log the walk with its duration first' : ''}</small></span>
          <Button wide={false} disabled={busy} onClick={() => void claim(q.id)}>Claim</Button>
        </section>
      ))}
      {questError && <p className="form-error" role="alert">{questError}</p>}
      {offerAvailable ? <section className="panel"><ChallengeOffer /></section> : <ChallengeProgress />}
      {invited.map(f => (
        <section className="panel friend-row" key={f.id}>
          <span className="friend-name"><PersonAvatar person={other(f)} size={40} /><span><strong>{other(f).name}</strong> invited you to be friends</span></span>
          <div className="action-group">
            <Button wide={false} disabled={busy} onClick={() => void respond(f.id, 'ACCEPTED')}>Accept</Button>
            <Button wide={false} variant="secondary" disabled={busy} onClick={() => void respond(f.id, 'REJECTED')}>Decline</Button>
          </div>
        </section>
      ))}
      {inviteRequests.map(i => <InviteRequestCard key={i.id} invitation={i} onDone={() => reload(true)} />)}
      {plans.map(i => <PlanCard key={i.id} invitation={i} other={planPartner(i)} onDone={() => reload(true)} />)}
      <section className="panel">
        <h2>Recent</h2>
        {items.length ? items.map(item => {
          const Icon = icons[item.kind]
          const body = (
            <>
              {item.person ? <PersonAvatar person={item.person} size={40} /> : <span className={`fj-icon-box sm ${item.kind === 'xp' ? 'yellow' : 'mint'}`}><Icon size={17} /></span>}
              <div><strong>{item.title}</strong><small>{[item.detail, new Date(item.at).toLocaleString([], item.allDay ? { weekday: 'short', month: 'short', day: 'numeric' } : { weekday: 'short', hour: '2-digit', minute: '2-digit' })].filter(Boolean).join(' · ')}</small></div>
              {Date.parse(item.at) > lastSeen && <span className="notif-dot" aria-label="New" />}
            </>
          )
          if (item.invitation) {
            return <details className="notif-item notif-details" key={item.id}><summary>{body}</summary><InviteDetails invitation={item.invitation} /></details>
          }
          return item.to ? <Link className="notif-item" key={item.id} to={item.to}>{body}</Link> : <div className="notif-item" key={item.id}>{body}</div>
        }) : <EmptyState title="Nothing new">XP you earn, challenge updates and what your friends are doing will show up here.</EmptyState>}
      </section>
    </AppShell>
  )
}
