import { useEffect, useState, type FormEvent } from 'react'
import { Check, CircleStop, Pause, Play, Star } from 'lucide-react'
import { Link, Navigate, useLocation, useNavigate } from 'react-router-dom'
import { AppShell } from '../components/AppShell'
import { Button, Field, PageHeader, SummaryRow } from '../components/UI'
import { EmptyState } from '../components/ProgressUI'
import { LogHistory } from '../components/LogHistory'
import { CreatureRing } from '../components/CreatureRing'
import { Mascot } from '../components/Mascot'
import { InviteMatchPrompt } from '../components/Invitations'
import { useAppStore } from '../store/AppStore'
import { activityReferences, activityScore, activityXpForDay, dateKey, estimateCaloriesBurned, eventOf, localInput, replaceActivityReferences, round, signedXp, validateActivity } from '../services/businessRules'
import { fetchActivityReferences } from '../services/referenceApi'
import type { Activity, ActivityReference } from '../types'

export function ActivityLogPage(){
  const {state,startActivity}=useAppStore()
  const xp=round(state.ledger.filter(t=>t.eventDate===dateKey()&&(t.sourceType==='ACTIVITY'||t.sourceType==='ACTIVITY_EDIT')).reduce((n,t)=>n+t.points,0))
  return (
    <AppShell active="activity" className="activity-shell">
      <header className="log-hero">
        <div>
          <h1>Activity history</h1>
          <p>Past sessions stay editable for 48 hours.</p>
        </div>
        <Link className="button primary" to="/activity" onClick={()=>startActivity()}>Log activity</Link>
      </header>
      <section className="activity-banner">
        <div>
          <p className="eyebrow">Today’s activity XP</p>
          <h2>{xp} <span>/ 60 XP</span></h2>
          <p>Each activity has its own scoring. All activities share a 60 XP daily limit.</p>
        </div>
        <progress aria-label="Daily activity XP" value={xp} max={60}/>
      </section>
      <LogHistory kind="activity"/>
    </AppShell>
  )
}
export function ActivityDetailsPage(){
  const {state,setDraftActivity,startActivity}=useAppStore();const navigate=useNavigate();const draft=state.draftActivity
  const [references,setReferences]=useState<ActivityReference[]>([...activityReferences])
  const [catalogNotice,setCatalogNotice]=useState('')
  const [id,setId]=useState(draft.activityId||'walking')
  const [at,setAt]=useState(localInput(draft.eventAt||new Date()))
  const [one,setOne]=useState(draft.detail1Value==null?'':String(draft.detail1Value))
  const [two,setTwo]=useState(draft.detail2Value==null?'':String(draft.detail2Value))
  const [burn,setBurn]=useState(draft.caloriesBurned==null?'':String(draft.caloriesBurned))
  const [error,setError]=useState('')
  useEffect(()=>{ if(!state.editingActivityId) startActivity() },[])
  useEffect(()=>{let active=true;void fetchActivityReferences().then(rows=>{if(!active)return;replaceActivityReferences(rows);setReferences([...rows]);setId(current=>rows.some(row=>row.id===current)?current:rows[0]?.id??current);setCatalogNotice('')}).catch(()=>{if(active)setCatalogNotice('Using the built-in activity catalogue while the server catalogue is unavailable.')});return()=>{active=false}},[])
  const ref=references.find(r=>r.id===id)??references[0]
  if(!ref)return <AppShell active="activity"><PageHeader title="Log activity" back/><p className="form-error" role="alert">No activities are available right now.</p></AppShell>
  const values=():Partial<Activity>=>({activityId:id,type:ref.name,eventAt:at,detail1Value:one===''?undefined:Number(one),detail2Value:two===''?undefined:Number(two),caloriesBurned:burn===''?undefined:Number(burn)})
  const review=(e:FormEvent)=>{e.preventDefault();try{const next=values();validateActivity(next,state.activities,state.editingActivityId);setDraftActivity(next);navigate('/activity/review')}catch(e){setError(e instanceof Error?e.message:'Check your details.')}}
  const startTimer=()=>{setDraftActivity({activityId:id,type:ref.name,eventAt:new Date().toISOString(),startTime:new Date().toLocaleTimeString()});navigate('/activity/timer')}
  return (
    <AppShell active="activity" className="activity-shell figma-activity">
      <header className="fj-act-head">
        <h1>{state.editingActivityId ? 'Edit activity' : 'Activity'}</h1>
        <p>{new Date(at || Date.now()).toLocaleTimeString([], { hour: 'numeric', minute: '2-digit' })}</p>
      </header>

      <form className="fj-act-form" onSubmit={review}>
        <label className="fj-act-select">
          <span>Activity item</span>
          <select value={id} onChange={e=>{setId(e.target.value);setOne('');setTwo('');setBurn('')}} aria-label="Activity">
            {references.map(r=><option key={r.id} value={r.id}>{r.name}</option>)}
          </select>
          {catalogNotice && <small>{catalogNotice}</small>}
        </label>

        {!state.editingActivityId && (
          <button type="button" className="fj-btn yellow full" onClick={startTimer}>Start now</button>
        )}

        <div className="fj-or-line"><i /><span>Or Enter manually</span><i /></div>

        <div className="fj-act-grid">
          <Field label={ref.detail1Name} type="number" required min="0.01" max="999999.99" step="0.01" value={one} onChange={e=>setOne(e.target.value)} placeholder={ref.detail1Unit} />
          {ref.detail2Name ? (
            <Field label={ref.detail2Name} type="number" min="0" max="999999.99" step="0.01" value={two} onChange={e=>setTwo(e.target.value)} placeholder={ref.detail2Unit || 'optional'} />
          ) : (
            <Field label="Calories (optional)" type="number" min="0.01" max="50000" step="0.01" value={burn} onChange={e=>setBurn(e.target.value)} placeholder="kcal" />
          )}
          <Field label="Date" type="datetime-local" required min={localInput(new Date(Date.now()-48*3600000))} max={localInput()} value={at} onChange={e=>setAt(e.target.value)} />
          {ref.detail2Name ? (
            <Field label="Calories (optional)" type="number" min="0.01" max="50000" step="0.01" value={burn} onChange={e=>setBurn(e.target.value)} placeholder="kcal" />
          ) : (
            <div className="fj-act-xp-note"><strong>{activityScore(values())} XP</strong><span>before daily 60 XP cap</span></div>
          )}
        </div>

        {error && <p className="form-error" role="alert">{error}</p>}
        <Button type="submit" variant="secondary" className="fj-log-outline">Log</Button>
        <p className="help-note compact"><Link to="/activity/history">View activity history</Link></p>
      </form>
    </AppShell>
  )
}

function formatClock(totalSeconds: number) {
  const safe = Math.max(0, Math.floor(totalSeconds))
  return `${String(Math.floor(safe / 60)).padStart(2, '0')}:${String(safe % 60).padStart(2, '0')}`
}

function parseClock(text: string): number | null {
  const match = text.trim().match(/^(\d{1,3})(?::(\d{1,2}))?$/)
  if (!match) return null
  const minutes = Number(match[1])
  const seconds = match[2] == null ? 0 : Number(match[2])
  if (!Number.isFinite(minutes) || !Number.isFinite(seconds) || seconds > 59) return null
  return minutes * 60 + seconds
}

function parseBoundedInt(raw: string, min: number, max: number): number | null {
  if (raw.trim() === '') return null
  const value = Number(raw)
  if (!Number.isFinite(value)) return null
  return Math.min(max, Math.max(min, Math.round(value)))
}

type TimerMode = 'up' | 'down'
type CountPhase = 'focusing' | 'resting'
type RoundStatus = 'not start' | 'ongoing' | 'completed'

export function TimerPage() {
  const navigate = useNavigate()
  const { state, setDraftActivity } = useAppStore()
  const type = state.draftActivity.type || 'Activity'

  const [mode, setMode] = useState<TimerMode>('up')
  const [running, setRunning] = useState(true)
  const [upSeconds, setUpSeconds] = useState(0)
  const [lapSeconds, setLapSeconds] = useState(0)
  const [laps, setLaps] = useState<number[]>([])

  const [roundCount, setRoundCount] = useState(4)
  const [focusMinutes, setFocusMinutes] = useState(10)
  const [restMinutes, setRestMinutes] = useState(1)
  const [roundText, setRoundText] = useState('4')
  const [focusText, setFocusText] = useState('10')
  const [restText, setRestText] = useState('1')
  const [clockText, setClockText] = useState('10:00')
  const [phase, setPhase] = useState<CountPhase>('focusing')
  const [currentRound, setCurrentRound] = useState(1)
  const [remaining, setRemaining] = useState(10 * 60)
  const [startedDown, setStartedDown] = useState(false)
  const [focusElapsed, setFocusElapsed] = useState(0)

  const focusSeconds = Math.max(1, focusMinutes) * 60
  const restSeconds = Math.max(0, restMinutes) * 60

  useEffect(() => {
    if (!running) return
    const interval = window.setInterval(() => {
      if (mode === 'up') {
        setUpSeconds((value) => value + 1)
        setLapSeconds((value) => value + 1)
        return
      }
      setRemaining((value) => Math.max(0, value - 1))
      setFocusElapsed((value) => (phase === 'focusing' ? value + 1 : value))
    }, 1000)
    return () => window.clearInterval(interval)
  }, [running, mode, phase])

  useEffect(() => {
    if (mode !== 'down' || !running || remaining > 0) return
    if (phase === 'focusing') {
      if (restSeconds > 0 && currentRound < roundCount) {
        setPhase('resting')
        setRemaining(restSeconds)
        return
      }
      if (currentRound < roundCount) {
        setCurrentRound((round) => round + 1)
        setPhase('focusing')
        setRemaining(focusSeconds)
        return
      }
      setRunning(false)
      return
    }
    if (currentRound < roundCount) {
      setCurrentRound((round) => round + 1)
      setPhase('focusing')
      setRemaining(focusSeconds)
    } else {
      setRunning(false)
    }
  }, [remaining, mode, running, phase, currentRound, roundCount, restSeconds, focusSeconds])

  const switchMode = (next: TimerMode) => {
    setMode(next)
    setRunning(next === 'up')
    setUpSeconds(0)
    setLapSeconds(0)
    setLaps([])
    setPhase('focusing')
    setCurrentRound(1)
    setRemaining(Math.max(1, focusMinutes) * 60)
    setClockText(formatClock(Math.max(1, focusMinutes) * 60))
    setStartedDown(false)
    setFocusElapsed(0)
  }

  const showPhase = (next: CountPhase) => {
    if (startedDown) return
    setPhase(next)
    const seconds = next === 'focusing' ? Math.max(1, focusMinutes) * 60 : Math.max(0, restMinutes) * 60
    setRemaining(seconds)
    setClockText(formatClock(seconds))
  }

  const commitClock = () => {
    const parsed = parseClock(clockText)
    const fallback = phase === 'focusing' ? Math.max(1, focusMinutes) * 60 : Math.max(0, restMinutes) * 60
    const seconds = parsed ?? fallback
    if (phase === 'focusing') {
      const minutes = Math.min(180, Math.max(1, Math.round(seconds / 60) || 1))
      setFocusMinutes(minutes)
      setFocusText(String(minutes))
      setRemaining(minutes * 60)
      setClockText(formatClock(minutes * 60))
      return
    }
    const minutes = Math.min(60, Math.max(0, Math.round(seconds / 60)))
    setRestMinutes(minutes)
    setRestText(String(minutes))
    setRemaining(minutes * 60)
    setClockText(formatClock(minutes * 60))
  }

  const pauseUp = () => {
    if (running && lapSeconds > 0) {
      setLaps((current) => [...current, lapSeconds])
      setLapSeconds(0)
    }
    setRunning((value) => !value)
  }

  const startCountdown = () => {
    let nextFocus = focusMinutes
    let nextRest = restMinutes
    const parsed = parseClock(clockText)
    if (parsed != null) {
      const minutes = Math.round(parsed / 60)
      if (phase === 'focusing') {
        nextFocus = Math.min(180, Math.max(1, minutes || 1))
        setFocusMinutes(nextFocus)
        setFocusText(String(nextFocus))
      } else {
        nextRest = Math.min(60, Math.max(0, minutes))
        setRestMinutes(nextRest)
        setRestText(String(nextRest))
      }
    }
    setStartedDown(true)
    setPhase('focusing')
    setCurrentRound(1)
    setRemaining(Math.max(1, nextFocus) * 60)
    setFocusElapsed(0)
    setRunning(true)
  }

  const finish = (activeSeconds: number) => {
    const ref = activityReferences.find(r => r.id === state.draftActivity.activityId)
    const rounds = mode === 'down' ? currentRound : laps.length + (lapSeconds > 0 ? 1 : 0) || undefined
    setDraftActivity({
      duration: Math.max(0, activeSeconds / 60),
      // Whichever detail slot is measured in minutes/seconds is exactly what
      // the timer just measured. Weight Training's is "Total Sets" (a count,
      // not a duration) — the timer can't time that, but it did count
      // rounds, which is the same number, so use it directly rather than
      // making the user retype what the timer already tracked.
      ...(ref?.detail1Unit === 'minutes' ? { detail1Value: round(activeSeconds / 60) }
        : ref?.detail1Unit === 'seconds' ? { detail1Value: activeSeconds }
        : ref?.detail2Unit === 'minutes' ? { detail2Value: round(activeSeconds / 60) }
        : type === 'Weight Training' ? { detail1Value: rounds }
        : {}),
      startTime: state.draftActivity.startTime || new Date(Date.now() - activeSeconds * 1000).toLocaleTimeString([], { hour: '2-digit', minute: '2-digit' }),
    })
    navigate('/activity/details')
  }

  const downStatuses: RoundStatus[] = Array.from({ length: roundCount }, (_, index) => {
    const round = index + 1
    if (!startedDown || round > currentRound) return 'not start'
    if (round < currentRound) return 'completed'
    if (!running && remaining === 0 && currentRound === roundCount && phase === 'focusing') return 'completed'
    return 'ongoing'
  })

  return (
    <AppShell active="activity" className="timer-shell">
      <PageHeader
        title={type}
        back
        action={
          <button className="timer-mode-link" type="button" onClick={() => switchMode(mode === 'up' ? 'down' : 'up')}>
            {mode === 'up' ? 'Count Down' : 'Count Up'}
          </button>
        }
      />

      {mode === 'up' ? (
        <>
          <section className={`timer-display ${running ? 'running' : 'paused'}`}>
            <CreatureRing fraction={(upSeconds % 60) / 60} expression="focused" breathe={running} paused={!running} />
            <time>{formatClock(upSeconds)}</time>
            <p>{running ? 'You’re moving — keep it up!' : 'Paused. Ready when you are.'}</p>
          </section>
          <div className="timer-actions">
            <Button variant="secondary" onClick={pauseUp}>{running ? <><Pause size={20} fill="currentColor" /> Pause</> : <><Play size={20} fill="currentColor" /> Resume</>}</Button>
            <Button variant="danger" disabled={upSeconds === 0} onClick={() => finish(upSeconds)}><CircleStop size={20} /> Stop</Button>
          </div>
          <ol className="round-list">
            {(running || lapSeconds > 0) && (
              <li><span>Round {laps.length + 1}</span><b>{formatClock(lapSeconds)}</b></li>
            )}
            {[...laps].reverse().map((lap, index) => (
              <li key={`${laps.length - index}-${lap}`}><span>Round {laps.length - index}</span><b>{formatClock(lap)}</b></li>
            ))}
          </ol>
        </>
      ) : (
        <>
          <section className="countdown-card">
            <div className="timer-phase-tabs" role="tablist" aria-label="Timer phase">
              <button type="button" role="tab" className={phase === 'focusing' ? 'active' : ''} aria-selected={phase === 'focusing'} onClick={() => showPhase('focusing')}>Focusing</button>
              <button type="button" role="tab" className={phase === 'resting' ? 'active' : ''} aria-selected={phase === 'resting'} onClick={() => showPhase('resting')}>Resting</button>
            </div>
            <CreatureRing
              fraction={startedDown ? remaining / Math.max(1, phase === 'focusing' ? focusSeconds : restSeconds) : 1}
              expression={phase === 'resting' ? 'tired' : 'focused'}
              breathe={phase === 'focusing' && startedDown && running}
              paused={startedDown && !running}
            />
            {startedDown ? (
              <time>{formatClock(remaining)}</time>
            ) : (
              <input
                className="countdown-clock"
                aria-label={phase === 'focusing' ? 'Focus time' : 'Rest time'}
                inputMode="numeric"
                value={clockText}
                onChange={(event) => setClockText(event.target.value)}
                onBlur={commitClock}
                onKeyDown={(event) => {
                  if (event.key === 'Enter') (event.target as HTMLInputElement).blur()
                }}
              />
            )}
            {!startedDown ? (
              <Button onClick={startCountdown}><Play size={18} fill="currentColor" /> Start</Button>
            ) : (
              <Button onClick={() => setRunning((value) => !value)}>
                {running ? <><Pause size={18} fill="currentColor" /> Pause</> : <><Play size={18} fill="currentColor" /> Resume</>}
              </Button>
            )}
          </section>
          <div className="countdown-setup">
            <Field
              label="Rounds"
              inputMode="numeric"
              value={roundText}
              disabled={startedDown}
              onChange={(event) => {
                const raw = event.target.value
                if (!/^\d*$/.test(raw)) return
                setRoundText(raw)
                const next = parseBoundedInt(raw, 1, 20)
                if (next != null) setRoundCount(next)
              }}
              onBlur={() => setRoundText(String(roundCount))}
            />
            <Field
              label="Focus (min)"
              inputMode="numeric"
              value={focusText}
              disabled={startedDown}
              onChange={(event) => {
                const raw = event.target.value
                if (!/^\d*$/.test(raw)) return
                setFocusText(raw)
                const next = parseBoundedInt(raw, 1, 180)
                if (next == null) return
                setFocusMinutes(next)
                if (phase === 'focusing') {
                  setRemaining(next * 60)
                  setClockText(formatClock(next * 60))
                }
              }}
              onBlur={() => setFocusText(String(focusMinutes))}
            />
            <Field
              label="Rest (min)"
              inputMode="numeric"
              value={restText}
              disabled={startedDown}
              onChange={(event) => {
                const raw = event.target.value
                if (!/^\d*$/.test(raw)) return
                setRestText(raw)
                const next = parseBoundedInt(raw, 0, 60)
                if (next == null) return
                setRestMinutes(next)
                if (phase === 'resting') {
                  setRemaining(next * 60)
                  setClockText(formatClock(next * 60))
                }
              }}
              onBlur={() => setRestText(String(restMinutes))}
            />
          </div>
          <p className="round-setup-label">Set Rounds: <strong>{roundCount}</strong></p>
          <ol className="round-list">
            {downStatuses.map((status, index) => ({ status, round: index + 1 })).reverse().map(({ status, round }) => (
              <li key={round}>
                <span>Round {round}</span>
                <b className={`round-status ${status.replace(' ', '-')}`}>{status}</b>
              </li>
            ))}
          </ol>
          {startedDown && <Button variant="danger" className="top-gap" disabled={focusElapsed === 0} onClick={() => finish(focusElapsed)}><CircleStop size={18} /> Stop</Button>}
        </>
      )}
    </AppShell>
  )
}


/**
 * After the timer's Stop. finish() has already filled whichever of detail1/detail2
 * is measured in time; this page asks only for the other one (e.g. sets or reps).
 */
export function ActivityPostTimerPage() {
  const navigate = useNavigate()
  const { state, setDraftActivity } = useAppStore()
  const draft = state.draftActivity
  const ref = activityReferences.find(r => r.id === draft.activityId)
  // Hooks run before the guard below — React requires the same hooks in the
  // same order every render, so this cannot follow an early return.
  const [duration, setDuration] = useState(draft.duration != null ? String(round(draft.duration)) : '')
  const [one, setOne] = useState(draft.detail1Value != null ? String(draft.detail1Value) : '')
  const [two, setTwo] = useState(draft.detail2Value != null ? String(draft.detail2Value) : '')
  const [note, setNote] = useState(draft.note ?? '')
  const [burn, setBurn] = useState(draft.caloriesBurned != null ? String(draft.caloriesBurned) : '')
  const [error, setError] = useState('')

  // Only the timer sets startTime this way — anyone landing here without it
  // (a direct link, a refresh mid-flow) has no session to attach details to.
  if (!ref || !draft.startTime) return <Navigate to="/activity" replace />

  const oneKnown = draft.detail1Value != null
  const twoKnown = draft.detail2Value != null

  const continueToReview = (e: FormEvent) => {
    e.preventDefault()
    const durationValue = Number(duration)
    if (!Number.isFinite(durationValue) || durationValue <= 0) return setError('Enter how long the session lasted.')
    const oneValue = oneKnown ? draft.detail1Value : (one === '' ? undefined : Number(one))
    const twoValue = twoKnown ? draft.detail2Value : (two === '' ? undefined : Number(two))
    if (oneValue == null || !Number.isFinite(oneValue) || oneValue <= 0) return setError(`Enter ${ref.detail1Name.toLowerCase()}.`)
    setDraftActivity({
      duration: durationValue,
      detail1Value: oneValue,
      detail2Value: twoValue,
      note: note.trim() || undefined,
      caloriesBurned: burn === '' ? undefined : Number(burn),
    })
    navigate('/activity/review')
  }

  return (
    <AppShell active="activity">
      <PageHeader title="Details" subtitle={`${draft.type} — duration required.`} back />
      <section className="panel" style={{ display: 'flex', alignItems: 'center', gap: 14 }}>
        <Mascot expression="curious" size={48} watch />
        <div>
          <strong>Stay focused!</strong>
          <p className="muted" style={{ margin: 0 }}>Fill in your workout details below.</p>
        </div>
      </section>
      <form className="food-form" onSubmit={continueToReview}>
        <section className="panel" style={{ display: 'flex', flexDirection: 'column', gap: '1rem' }}>
          <Field label="Duration (min)" type="number" min="0.01" max="600" step="0.01" value={duration} onChange={e => setDuration(e.target.value)} required />
          {!oneKnown && (
            <Field label={ref.detail1Name} type="number" min="0.01" max="999999.99" step="0.01" value={one} onChange={e => setOne(e.target.value)} placeholder={ref.detail1Unit} required />
          )}
          {!twoKnown && ref.detail2Name && (
            <Field label={`${ref.detail2Name} (optional)`} type="number" min="0" max="999999.99" step="0.01" value={two} onChange={e => setTwo(e.target.value)} placeholder={ref.detail2Unit} />
          )}
          <Field label="Note (optional)" value={note} onChange={e => setNote(e.target.value)} maxLength={100} placeholder="Felt strong on squats" />
          {/* Not in the Figma frame, but the old manual form always had this —
              without it, calories burned would silently stay unset for every
              timer-based session, and "Activity this week" always reads 0 kcal. */}
          <Field label="Calories burned (optional)" type="number" min="0.01" max="50000" step="0.01" value={burn} onChange={e => setBurn(e.target.value)} placeholder="kcal" />
        </section>
        {error && <p role="alert" className="form-error">{error}</p>}
        <Button type="submit">Continue</Button>
      </form>
    </AppShell>
  )
}

export function ActivityReviewPage(){
  const {state,saveActivity}=useAppStore();const navigate=useNavigate();const [error,setError]=useState('');const [busy,setBusy]=useState(false);const draft=state.draftActivity
  const ref=activityReferences.find(r=>r.id===draft.activityId)
  // Same race as FoodReviewPage: saveActivity() clears draftActivity as part
  // of the same commit() that the caller's navigate('/activity/done') is
  // racing against, so this guard would otherwise win and redirect to the
  // log form first, right after a *successful* save — which is exactly what
  // it looks like nothing was saved. Render nothing while busy instead.
  if((!ref||!draft.eventAt||!draft.detail1Value))return busy ? null : <Navigate to="/activity/new" replace/>
  const day=dateKey(draft.eventAt)
  const preview={...draft,id:state.editingActivityId||'preview',type:ref.name,startTime:'',duration:0,xp:0,createdAt:state.activities.find(a=>a.id===state.editingActivityId)?.createdAt||new Date().toISOString()} as Activity
  // Compare the day with and without this save. An edit can also move the
  // activity off another date, which gives that date's XP back.
  const others=state.activities.filter(a=>a.id!==state.editingActivityId)
  const before=activityXpForDay(state.activities,day).dayTotal
  const daily=activityXpForDay([...others,preview],day).dayTotal
  const oldActivity=state.activities.find(a=>a.id===state.editingActivityId)
  const oldDay=oldActivity&&dateKey(eventOf(oldActivity))
  const movedAway=oldDay&&oldDay!==day?activityXpForDay(others,oldDay).dayTotal-activityXpForDay(state.activities,oldDay).dayTotal:0
  const delta=round(daily-before+movedAway)
  // Only the timer sets startTime — a manually-entered activity never visited
  // the Details screen, so Edit should return to the manual form, not there.
  const fromTimer = !!draft.startTime
  return (
    <AppShell active="activity">
      <PageHeader title="Review activity" subtitle={new Date(draft.eventAt).toLocaleString()} back />
      <p className="eyebrow" style={{ textAlign: 'right' }}>Your session</p>
      <div className="activity-review-rows">
        <div className="activity-review-row activity">
          <span className="activity-review-ring" />
          <div><span className="activity-review-label">Activity</span><strong>{ref.name}</strong></div>
          <span className="activity-review-dot" />
        </div>
        {/* draft.duration only exists for a timer session (TimerPage.finish
            sets it) — a manually-entered activity never has one. Falling
            back to detail1 here used to mislabel e.g. a 3km walk as
            "Duration: 3 km"; just omit the row when there is nothing real
            to show, rather than show something wrong. */}
        {!!draft.duration && (
          <div className="activity-review-row duration">
            <span className="activity-review-ring" />
            <div><span className="activity-review-label">Duration</span><strong>{round(draft.duration)} min</strong></div>
            <span className="activity-review-dot" />
          </div>
        )}
        <div className="activity-review-row metric">
          <span className="activity-review-ring" />
          <div><span className="activity-review-label">{ref.detail1Name}</span><strong>{draft.detail1Value} {ref.detail1Unit}</strong></div>
          <span className="activity-review-dot" />
        </div>
      </div>
      <div className="activity-review-note">
        <Mascot expression="proud" size={54} />
        <p className="activity-review-bubble">Great session! Ready to confirm?</p>
      </div>
      <section className="panel" style={{ marginTop: 16 }}>
        <SummaryRow label={ref.detail1Name} value={`${draft.detail1Value} ${ref.detail1Unit}`} />
        {draft.detail2Value != null && <SummaryRow label={ref.detail2Name} value={`${draft.detail2Value} ${ref.detail2Unit}`} />}
        <SummaryRow label="Calories burned" value={draft.caloriesBurned ? `${draft.caloriesBurned} kcal` : estimateCaloriesBurned(draft, state.profile.weight) ? `≈${estimateCaloriesBurned(draft, state.profile.weight)} kcal (estimated)` : 'Not recorded'} />
        <SummaryRow label="XP change after daily limit" value={`${delta > 0 ? '+' : ''}${delta} XP`} strong />
        <SummaryRow label="Activity XP for this date after saving" value={`${daily} / 60 XP`} />
        {draft.note && <SummaryRow label="Note" value={draft.note} />}
      </section>
      <p className="help-note">{state.editingActivityId ? 'This edit recalculates your existing reward and does not count as a new challenge day.' : daily === 60 ? 'You will reach the daily activity limit. The full activity still counts in your history.' : 'Saving a new activity also records an active date for an accepted challenge.'}</p>
      {error && <p className="form-error" role="alert">{error}</p>}
      <div className="two-actions">
        <Button variant="secondary" onClick={() => navigate(fromTimer ? '/activity/details' : '/activity/new')}>Edit</Button>
        <Button disabled={busy} onClick={() => {
          setBusy(true)
          void (async () => {
            try {
              const edited = Boolean(state.editingActivityId)
              const { log, xpChange } = await saveActivity()
              navigate('/activity/done', { replace: true, state: { id: log.id, xpChange, edited } })
            } catch (e) {
              setError(e instanceof Error ? e.message : 'Could not save activity.')
              setBusy(false)
            }
          })()
        }}><Check size={18} />{state.editingActivityId ? 'Save changes' : 'Confirm'}</Button>
      </div>
    </AppShell>
  )
}

/** Node 140-305 ("Activity done"): shown after Confirm. Previously saveActivity()
 * went straight back to /activity's history list with no confirmation at all. */
export function ActivityDonePage() {
  const { state } = useAppStore()
  const location = useLocation()
  const saved = location.state as { id?: string; xpChange?: number | null; edited?: boolean } | null
  const activity = state.activities.find(a => a.id === saved?.id && !a.deletedAt)
  const earned = activity ? round(state.ledger.filter(t => t.sourceLogId === activity.id).reduce((n, t) => n + t.points, 0)) : 0
  return (
    <AppShell active="activity">
      <PageHeader title={activity ? (saved?.edited ? 'Record Updated' : 'Activity logged') : 'Activity history'} />
      {activity && saved?.edited && saved.xpChange != null && (
        <p role="status" className="panel">Your XP has been adjusted by {signedXp(saved.xpChange)}.</p>
      )}
      {activity ? (
        <>
          <section className="activity-summary-card">
            <p className="activity-summary-head"><Star size={16} /> Activity Summary</p>
            <div className="activity-summary-row"><span>Earn</span><span className="pill">+{earned}pt</span></div>
            <p className="activity-summary-note">Keep it up! You're doing great!</p>
          </section>
          {!saved?.edited && <InviteMatchPrompt type="ACTIVITY" activityLogId={activity.id} />}
          <section className="panel success-panel">
            <Mascot expression="excited" size={110} celebrate />
            <p>Amazing work!</p>
            <Link className="button primary" to="/home">Done</Link>
            <Link className="text-link" to="/activity/history">View activity history</Link>
          </section>
        </>
      ) : (
        <EmptyState title="View your saved activities"><Link to="/activity/history">Open activity history</Link></EmptyState>
      )}
    </AppShell>
  )
}

export function LogAfterwardsPage(){return <Navigate to="/activity/new" replace/>}
