import { useState } from 'react'
import { Link, useNavigate } from 'react-router-dom'
import { Pencil, Plus, Trash2 } from 'lucide-react'
import { useAppStore } from '../store/AppStore'
import { activityReferences, dateKey, eventError, eventOf, mealLabel, round, signedXp } from '../services/businessRules'
import { ConfirmDialog, EmptyState, InfoDialog } from './ProgressUI'
import { Field } from './UI'
import type { Activity, Meal } from '../types'

const TIME_FORMAT: Intl.DateTimeFormatOptions = { day: 'numeric', month: 'short', hour: '2-digit', minute: '2-digit' }

export function LogHistory({ kind }: { kind: 'food' | 'activity' }) {
  const { state, startMeal, startActivity, deleteLog } = useAppStore()
  const navigate = useNavigate()
  const [day, setDay] = useState(dateKey())
  const [pending, setPending] = useState<string>()
  const [message, setMessage] = useState('')
  const [deleted, setDeleted] = useState<{ xpChange: number | null }>()

  const logs: (Meal | Activity)[] = kind === 'food' ? state.meals : state.activities
  const list = logs
    .filter(l => !l.deletedAt && (!day || (eventOf(l) && dateKey(eventOf(l)) === day)))
    .sort((a, b) => eventOf(b).localeCompare(eventOf(a)))

  const start = (id?: string) => (kind === 'food' ? startMeal(id) : startActivity(id))
  const edit = (id: string) => {
    start(id)
    navigate(`/${kind}`)
  }
  const confirmDelete = async (id: string) => {
    try {
      setMessage('')
      setDeleted({ xpChange: await deleteLog(kind, id) })
    } catch (e) {
      setMessage(e instanceof Error ? e.message : 'Could not delete entry.')
    }
    setPending(undefined)
  }

  return (
    <section className="panel">
      <div className="history-toolbar">
        <h2>{kind === 'food' ? 'Food' : 'Activity'} history</h2>
        <Field label="Show date" type="date" max={dateKey()} value={day} onChange={e => setDay(e.target.value)} />
        <button className="text-link" onClick={() => setDay('')}>All dates</button>
      </div>
      {message && <p role="status" className="help-note">{message}</p>}

      {!list.length ? (
        <EmptyState title="No entries here yet">
          Choose another date or add your first entry.
          <Link className="text-link" to={`/${kind}`} onClick={() => start()}><Plus size={16} />Log {kind}</Link>
        </EmptyState>
      ) : (
        <div className="history-list">
          {list.map(log => (
            <HistoryCard key={log.id} log={log} onEdit={() => edit(log.id)} onDelete={() => setPending(log.id)} />
          ))}
        </div>
      )}

      {pending && (
        <ConfirmDialog title="Delete this entry?" onClose={() => setPending(undefined)} onConfirm={() => void confirmDelete(pending)}>
          It will disappear from your history and its XP will be recalculated. A record of the deletion is kept. Your accepted challenge activity will not change.
        </ConfirmDialog>
      )}
      {deleted && (
        <InfoDialog title="Record Deleted" onClose={() => setDeleted(undefined)}>
          {deleted.xpChange == null ? 'XP and daily totals have been recalculated.' : `XP adjustment: ${signedXp(deleted.xpChange)}`}
        </InfoDialog>
      )}
    </section>
  )
}

function HistoryCard({ log, onEdit, onDelete }: { log: Meal | Activity; onEdit: () => void; onDelete: () => void }) {
  const { state } = useAppStore()
  const at = eventOf(log)
  const locked = eventError(at)
  const food = 'items' in log
  const xp = round(state.ledger.filter(t => t.sourceLogId === log.id).reduce((n, t) => n + t.points, 0))
  const hint = locked
    ? 'Read only · 48-hour edit window closed'
    : food ? 'Editing recalculates daily nutrition XP.' : 'Editing recalculates activity XP within the daily cap.'

  return (
    <article className="history-card">
      <div className="section-title">
        <div>
          <h3>{food && at ? mealLabel(at) : log.type}</h3>
          <time>{at ? new Date(at).toLocaleString([], TIME_FORMAT) : 'Date unavailable'}</time>
        </div>
        {!food && <span className="pill">{xp} XP</span>}
      </div>

      {food ? (
        <ul className="food-summary">
          {log.items.map(item => (
            <li key={item.id}>
              <span>
                {item.name}
                <small>{item.weightG != null ? `${item.weightG} g` : item.quantity} · {item.nutritionSource ?? 'Older entry'}</small>
              </span>
              <span>
                {round(item.calories)} kcal
                <small>{item.proteinG == null ? 'Macros missing' : `P ${round(item.proteinG)} · C ${round(item.carbsG ?? 0)} · F ${round(item.fatG ?? 0)} g`}</small>
              </span>
            </li>
          ))}
        </ul>
      ) : (
        <p>
          {activityDetails(log)}
          {log.caloriesBurned != null && ` · ${log.caloriesBurned} kcal burned`}
        </p>
      )}

      <div className="history-actions">
        <small>{hint}</small>
        <div className="action-group">
          <button className="button secondary" disabled={!!locked} title={locked || undefined} onClick={onEdit}><Pencil size={15} />Edit</button>
          <button className="icon-button" disabled={!!locked} title={locked || undefined} aria-label={`Delete ${food ? 'food' : log.type} entry`} onClick={onDelete}><Trash2 size={18} /></button>
        </div>
      </div>
    </article>
  )
}

function activityDetails(log: Activity) {
  const ref = activityReferences.find(r => r.id === log.activityId)
  if (!ref) return 'Older entry: select an activity and enter its required details to calculate XP.'
  const second = log.detail2Value != null ? ` · ${ref.detail2Name}: ${log.detail2Value} ${ref.detail2Unit}` : ''
  return `${ref.detail1Name}: ${log.detail1Value} ${ref.detail1Unit}${second}`
}
