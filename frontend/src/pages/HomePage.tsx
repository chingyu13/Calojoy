import { Camera, ChevronDown, Drumstick, Flame, Footprints, IceCreamCone, Salad, Trophy, UtensilsCrossed } from 'lucide-react'
import { Link } from 'react-router-dom'
import { AppShell } from '../components/AppShell'
import { Mascot } from '../components/Mascot'
import { useAppStore } from '../store/AppStore'
import {
  caloriesFor,
  challengeProgress,
  dateKey,
  eventOf,
  mealLabel,
  nutritionBalance,
  nutritionXp,
  round,
  shiftDay,
  weekStart,
} from '../services/businessRules'

function dayLabel(day: string) {
  return new Date(`${day}T12:00:00`).toLocaleDateString(undefined, { weekday: 'short' })
}

export function HomePage() {
  const { state, startMeal, startActivity } = useAppStore()
  const day = dateKey()
  const streak = state.challenges.find(c => c.status === 'ongoing')
  // The bars compare today's food with today's target; the XP itself is
  // whatever the backend awarded.
  const balance = nutritionBalance(state.meals, day, state.targets)
  const foodXp = nutritionXp(state.ledger, day)
  const activityXp = round(
    state.ledger
      .filter(t => t.eventDate === day && (t.sourceType === 'ACTIVITY' || t.sourceType === 'ACTIVITY_EDIT'))
      .reduce((n, t) => n + t.points, 0),
  )
  const goalPct = Math.min(100, Math.round(((foodXp / 11) * 0.7 + (activityXp / 60) * 0.3) * 100))
  const calorieMetric = balance.metrics.find(m => m.label === 'Calories')
  const proteinMetric = balance.metrics.find(m => m.label === 'Protein')
  const carbsMetric = balance.metrics.find(m => m.label === 'Carbohydrates')
  const fatMetric = balance.metrics.find(m => m.label === 'Fat')
  const calories = calorieMetric?.known ? round(calorieMetric.value) : 0
  const calorieDelta = calorieMetric && calorieMetric.target
    ? round(calorieMetric.target - calories)
    : 0

  const burned = round(
    state.activities
      .filter(a => !a.deletedAt && eventOf(a) && dateKey(eventOf(a)) >= weekStart() && dateKey(eventOf(a)) <= day)
      .reduce((n, a) => n + caloriesFor(a, state.profile.weight), 0),
  )
  const weeklyTarget = state.targets?.weeklyActivityKcal ?? 0
  const burnDelta = weeklyTarget ? round(burned - weeklyTarget) : 0

  const weekDays = Array.from({ length: 8 }, (_, i) => shiftDay(day, i - 7))
  const weekScores = weekDays.map(d => {
    const pts = nutritionXp(state.ledger, d)
    const act = round(
      state.ledger
        .filter(t => t.eventDate === d && (t.sourceType === 'ACTIVITY' || t.sourceType === 'ACTIVITY_EDIT'))
        .reduce((n, t) => n + t.points, 0),
    )
    return { day: d, food: pts, act, score: pts + act }
  })
  // Scale against the highest day THIS WEEK, not the 11+60 theoretical daily
  // cap — almost no one earns every point every day, so measuring against
  // that ceiling left realistic scores (e.g. 2/11, or 10/60) indistinguishable
  // from 0 at the floor height. The floor (8px) is still the true zero: we
  // scale the max, never stretch the minimum, so a real 0 stays visibly flat
  // rather than being pulled up to look like it earned something.
  const weekMax = Math.max(1, ...weekScores.map(w => w.score))
  const weekBars = weekScores.map(w => ({ ...w, height: Math.max(8, Math.round((w.score / weekMax) * 54)) }))

  const activityWeekBars = weekDays.map(d => {
    const act = round(
      state.activities
        .filter(a => !a.deletedAt && eventOf(a) && dateKey(eventOf(a)) === d)
        .reduce((n, a) => n + caloriesFor(a, state.profile.weight), 0),
    )
    const max = Math.max(1, ...state.activities.filter(a => !a.deletedAt).map(a => caloriesFor(a, state.profile.weight)), 100)
    return { day: d, height: Math.max(6, Math.round((act / max) * 40)), active: d === day }
  })

  const todayXp = round(state.ledger.filter(t => t.eventDate === day).reduce((n, t) => n + t.points, 0))
  const logs = [
    ...state.meals
      .filter(m => !m.deletedAt && eventOf(m) && dateKey(eventOf(m)) === day)
      .map(m => ({
        id: m.id,
        at: eventOf(m),
        title: mealLabel(eventOf(m)),
        detail: `${m.items.map(i => i.name).join(', ')}${m.items.length ? ` · ${round(m.items.reduce((n, i) => n + (i.calories || 0), 0))} kcal` : ''}`,
        kind: 'food' as const,
        xp: null as number | null,
      })),
    ...state.activities
      .filter(a => !a.deletedAt && eventOf(a) && dateKey(eventOf(a)) === day)
      .map(a => ({
        id: a.id,
        at: eventOf(a),
        title: a.type,
        detail: `${a.detail1Value ?? '—'}${a.caloriesBurned != null ? ` · ${a.caloriesBurned} kcal` : ''}`,
        kind: 'activity' as const,
        xp: round(state.ledger.filter(t => t.sourceLogId === a.id).reduce((n, t) => n + t.points, 0)),
      })),
  ].sort((a, b) => a.at.localeCompare(b.at))

  // One short nudge for the macro furthest below its band (the full sentence
  // from nutritionBalance() was too long for the card).
  const behind = balance.metrics
    .filter(m => m.known && !m.inBand && m.percent < 0.8 && m.label !== 'Calories')
    .sort((a, b) => a.percent - b.percent)[0]
  const nudge = behind
    ? {
        title: { Protein: 'Eat Protein!!', Carbohydrates: 'Eat whole grains!!', Fat: 'Add healthy fats!!' }[behind.label] ?? 'Next step',
        detail: `Win +${behind.reward} XP for a balanced day!`,
      }
    : null

  // The creature behind the suggestions wears the day: asleep late at night, sad when
  // well over the calorie target, otherwise brightening from calm to excited with the goal.
  const hour = new Date().getHours()
  const overTarget = calorieMetric?.target ? calories > calorieMetric.target * 1.15 : false
  const peekFace = hour >= 23 || hour < 5 ? { expression: 'sleepy' as const }
    : overTarget ? { expression: 'sad' as const }
    : { mood: goalPct / 100 }

  return (
    <AppShell active="home" className="home-shell figma-home">
      <section className="fj-card fj-daily">
        <div className="fj-daily-title">
          <p>Daily Fitness</p>
          {streak && <Link className="fj-pill yellow fj-streak" to="/notifications">🔥 {challengeProgress(streak)} / {streak.target} days</Link>}
          <span className="fj-daily-toggle" aria-hidden="true"><ChevronDown size={14} strokeWidth={2.6} /></span>
        </div>
        <div className="fj-daily-body">
          <div className="fj-daily-stats">
            <div className="fj-pct-row">
              <strong>{goalPct}%</strong>
              <span>Today’s<br />Goal</span>
            </div>
            <p className="fj-food-pts">{foodXp} / 11 XP on Food</p>
            <p className="fj-act-pts">{activityXp} / 60 XP on Activity</p>
          </div>
          <div className="fj-spark">
            <div className="fj-spark-bars" aria-hidden="true">
              {weekBars.map((bar, index) => (
                <i key={bar.day} style={{ height: `${bar.height}px` }} className={`spark-${index % 5}`} />
              ))}
            </div>
            <div className="fj-spark-labels">
              {weekBars.map(bar => <span key={bar.day}>{dayLabel(bar.day)}</span>)}
            </div>
          </div>
        </div>
      </section>

      <div className="fj-split">
        <section className="fj-card fj-cal-card">
          <span className="fj-pill yellow">Calories today</span>
          <div className="fj-metric-line">
            <span className="fj-icon-box yellow"><Salad size={18} /></span>
            <strong>{calories.toLocaleString()} kcal</strong>
          </div>
          <p className="fj-delta food">
            {calorieDelta >= 0 ? `+${calorieDelta}` : calorieDelta} kcal to target
          </p>
          <div className="fj-mini-bars">
            {[['Protein', proteinMetric], ['Carbs', carbsMetric], ['Fat', fatMetric]].map(([label, metric]) => (
              <div className="fj-mini-row" key={label as string}>
                <div className="fj-mini-track"><i style={{ width: `${Math.min(100, ((metric as typeof fatMetric)?.percent ?? 0) * 100)}%` }} /></div>
                <span>{label as string}</span>
              </div>
            ))}
          </div>
          <div className="fj-actions">
            <Link className="fj-btn yellow" to="/food" onClick={() => startMeal()}>Log Food</Link>
            <Link className="fj-cam" to="/food/capture" onClick={() => startMeal()} aria-label="Take a food photo"><Camera size={20} /></Link>
          </div>
        </section>

        <section className="fj-card fj-act-card">
          <span className="fj-pill pink">Activity this week</span>
          <div className="fj-metric-line">
            <span className="fj-icon-box coral"><Flame size={18} /></span>
            <strong>{burned.toLocaleString()} kcal</strong>
          </div>
          <p className={burnDelta >= 0 ? 'fj-delta up-pink' : 'fj-delta down'}>
            {burnDelta >= 0 ? `+${burnDelta}` : burnDelta} kcal vs week target
          </p>
          <div className="fj-act-bars" aria-hidden="true">
            {activityWeekBars.map(bar => (
              <i key={bar.day} style={{ height: `${bar.height}px` }} className={bar.active ? 'hot' : ''} />
            ))}
          </div>
          <div className="fj-actions">
            <Link className="fj-btn pink" to="/activity" onClick={() => startActivity()}>Log Activity</Link>
          </div>
        </section>
      </div>

      <h2 className="fj-suggest-head">Suggested For you</h2>

      {/* The creature peeks over the suggestions and glances at whatever you reach for. */}
      <div className="fj-suggest">
      <Mascot {...peekFace} size={96} watch className="fj-peek" />
      {nudge && (
        <section className="fj-card fj-suggest-row">
          <span className="fj-icon-box sm yellow"><Drumstick size={18} /></span>
          <div className="fj-suggest-copy">
            <strong>{nudge.title}</strong>
            <small>{nudge.detail}</small>
          </div>
          <Link className="fj-btn ghost" to="/food" onClick={() => startMeal()}>log</Link>
          <Link className="fj-cam" to="/food/capture" onClick={() => startMeal()} aria-label="Camera"><Camera size={18} /></Link>
        </section>
      )}

      <section className="fj-card fj-suggest-row">
        <span className="fj-icon-box sm mint"><Footprints size={18} /></span>
        <div className="fj-suggest-copy">
          <strong>A short walk</strong>
          <small>~20 min · earns activity XP</small>
        </div>
        <Link className="fj-btn calm" to="/activity" onClick={() => startActivity()}>Start</Link>
      </section>
      </div>

      <div className="fj-today-head">
        <h2>Today</h2>
        <span className="fj-pill yellow-solid">{todayXp} XP earned</span>
      </div>

      <section className="fj-today-list">
        {logs.length ? logs.map(log => (
          <Link
            key={`${log.kind}-${log.id}`}
            className="fj-today-item"
            to={log.kind === 'food' ? '/food/history' : '/activity/history'}
          >
            <span className={`fj-icon-box sm ${log.kind === 'activity' ? 'blue' : log.title === 'Snack' ? 'purple' : 'yellow'}`}>
              {log.kind === 'activity' ? <Footprints size={17} /> : log.title === 'Snack' ? <IceCreamCone size={17} /> : <UtensilsCrossed size={17} />}
            </span>
            <div>
              <strong>{log.title}</strong>
              <small>{log.detail} · {new Date(log.at).toLocaleTimeString([], { hour: '2-digit', minute: '2-digit' })}</small>
            </div>
            {log.xp != null && log.xp !== 0 && (
              <span className={`fj-xp-chip ${log.kind}`}>{log.xp > 0 ? `+${log.xp}` : log.xp}</span>
            )}
          </Link>
        )) : (
          <div className="fj-empty">
            <Trophy size={18} />
            <p>Nothing logged yet — start with food or a short walk.</p>
          </div>
        )}
      </section>
    </AppShell>
  )
}
