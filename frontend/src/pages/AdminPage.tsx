import { useEffect, useState, type FormEvent } from 'react'
import { LogOut, RefreshCw } from 'lucide-react'
import { AppShell } from '../components/AppShell'
import { Button, Field, PageHeader, SelectField } from '../components/UI'
import { adminApi, QUEST_LABELS, type AdminStats, type SentQuest } from '../services/adminApi'
import { useAppStore } from '../store/AppStore'

// One KPI card: a title and one or more labelled numbers side by side.
function Stat({ label, values }: { label: string; values: [string, number][] }) {
  return (
    <section className="panel admin-stat">
      <h3>{label}</h3>
      <div>
        {values.map(([name, value]) => (
          <p key={name}><strong>{value}</strong><small>{name}</small></p>
        ))}
      </div>
    </section>
  )
}

export function AdminPage() {
  const { signOut } = useAppStore()
  const [stats, setStats] = useState<AdminStats | null>(null)
  const [quests, setQuests] = useState<SentQuest[]>([])
  const [message, setMessage] = useState('')
  const [error, setError] = useState('')
  const [busy, setBusy] = useState(false)
  const [updatedAt, setUpdatedAt] = useState('')
  const [quest, setQuest] = useState({ action: 'OPEN_APP' as SentQuest['action'], points: '5', minutes: '30', target: 'all', targetSql: '' })

  const run = async (task: () => Promise<void>) => {
    setBusy(true)
    setError('')
    setMessage('')
    try {
      await task()
    } catch (e) {
      setError(e instanceof Error ? e.message : 'Something went wrong.')
    } finally {
      setBusy(false)
    }
  }
  const load = () => run(async () => {
    const [nextStats, nextQuests] = await Promise.all([adminApi.stats(), adminApi.quests()])
    setStats(nextStats)
    setQuests(nextQuests ?? [])
    setUpdatedAt(new Date().toLocaleTimeString([], { hour: '2-digit', minute: '2-digit' }))
  })
  useEffect(() => { void load() }, [])

  const regroup = () => {
    if (!window.confirm("Rebuild this week's groups now? Everyone's current group will change.")) return
    void run(async () => {
      setStats(await adminApi.regroup())
      setMessage("This week's groups were rebuilt.")
    })
  }

  const send = (event: FormEvent) => {
    event.preventDefault()
    void run(async () => {
      const sent = await adminApi.sendQuest({
        action: quest.action,
        points: Number(quest.points),
        minutes: Number(quest.minutes),
        targetSql: quest.target === 'sql' ? quest.targetSql : '',
      })
      setMessage(`Sent to ${sent?.sent ?? 0} user${sent?.sent === 1 ? '' : 's'}.`)
      setQuests((await adminApi.quests()) ?? [])
    })
  }

  const friendships = stats?.friendships ?? {}
  return (
    <AppShell className="admin-shell">
      <PageHeader
        title="Calojoy Admin"
        subtitle={updatedAt ? `Updated ${updatedAt}` : 'Loading…'}
        action={
          <div className="action-group">
            <Button variant="secondary" wide={false} disabled={busy} onClick={() => void load()}><RefreshCw size={16} />Refresh</Button>
            <Button variant="ghost" wide={false} onClick={() => void signOut()}><LogOut size={16} />Sign out</Button>
          </div>
        }
      />
      {error && <p className="form-error" role="alert">{error}</p>}
      {message && <p className="help-note" role="status">{message}</p>}

      {stats && (
        <div className="admin-kpis">
          <Stat label="Users" values={[['total', stats.users], ['with a profile', stats.usersWithProfile]]} />
          <Stat label="Active users" values={[['last 7 days', stats.activeUsers]]} />
          <Stat label="Groups" values={[['this week', stats.activeGroups]]} />
          <Stat label="Friendships" values={[['accepted', friendships.ACCEPTED ?? 0], ['pending', friendships.PENDING ?? 0], ['rejected', friendships.REJECTED ?? 0]]} />
          <Stat label="Activity logs" values={[['today', stats.activityLogsToday], ['last 7 days', stats.activityLogsLast7Days]]} />
          <Stat label="Food logs" values={[['today', stats.foodLogsToday], ['last 7 days', stats.foodLogsLast7Days]]} />
        </div>
      )}

      <div className="admin-columns">
        <section className="panel">
          <h2>Send a quest</h2>
          <p className="muted">Shows up in Alerts. People who do it before it ends get the XP.</p>
          <form className="admin-form" onSubmit={send}>
            <SelectField label="Do this" value={quest.action} onChange={e => setQuest({ ...quest, action: e.target.value as SentQuest['action'] })}>
              {Object.entries(QUEST_LABELS).map(([value, label]) => <option key={value} value={value}>{label}</option>)}
            </SelectField>
            <div className="split-fields">
              <Field label="XP" type="number" min="1" max="100" required value={quest.points} onChange={e => setQuest({ ...quest, points: e.target.value })} />
              <Field label="Within (minutes)" type="number" min="1" max="1440" required value={quest.minutes} onChange={e => setQuest({ ...quest, minutes: e.target.value })} />
            </div>
            <SelectField label="Send to" value={quest.target} onChange={e => setQuest({ ...quest, target: e.target.value })}>
              <option value="all">Everyone with a profile</option>
              <option value="sql">Users from a SQL query</option>
            </SelectField>
            {quest.target === 'sql' && (
              <label className="field">
                <span>SELECT returning user ids</span>
                <textarea required rows={3} placeholder="SELECT user_id FROM users WHERE city_id = 1" value={quest.targetSql} onChange={e => setQuest({ ...quest, targetSql: e.target.value })} />
              </label>
            )}
            <Button type="submit" wide={false} disabled={busy}>Send quest</Button>
          </form>
        </section>

        <section className="panel">
          <h2>Weekly groups</h2>
          <p className="muted">Groups are built every Monday. Rebuild them now to include people who joined this week.</p>
          <Button wide={false} disabled={busy} onClick={regroup}>Regroup now</Button>
        </section>
      </div>

      <section className="panel">
        <h2>Recent quests</h2>
        {quests.length ? (
          <div className="table-scroll">
            <table>
              <thead><tr><th>Quest</th><th className="number-cell">XP</th><th className="number-cell">Done / sent</th><th>Sent</th><th>Ends</th></tr></thead>
              <tbody>
                {quests.map(q => (
                  <tr key={q.id}>
                    <td>{QUEST_LABELS[q.action]}</td>
                    <td className="number-cell">{q.points}</td>
                    <td className="number-cell">{q.completed} / {q.sent}</td>
                    <td>{new Date(q.createdAt).toLocaleString()}</td>
                    <td>{new Date(q.expiresAt).toLocaleString()}</td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        ) : <p className="muted">No quests sent yet.</p>}
      </section>
    </AppShell>
  )
}
