import { useEffect, useRef, type ReactNode } from 'react'
import { nutritionBalance, round } from '../services/businessRules'

export function EmptyState({ title, children, action }: { title: string; children: ReactNode; action?: ReactNode }) {
  return <div className="empty-panel"><h3>{title}</h3><p>{children}</p>{action}</div>
}
export function BalancePanel({ balance }: { balance: ReturnType<typeof nutritionBalance> }) {
  return <section className="panel"><div className="section-title"><h2>Nutrition balance</h2><span className="pill">{balance.points} / 11 XP</span></div><div className="balance-grid">{balance.metrics.map(m => <div className="balance-item" key={m.label}><div className="section-title"><strong>{m.label}</strong><span className={m.inBand ? 'status-good' : 'muted'}>{!m.known ? 'Incomplete' : m.inBand ? 'In range' : m.percent > m.high ? 'Above range' : 'Below range'}</span></div><div className="balance-value">{m.known ? round(m.value).toLocaleString() : '—'} <small>/ {round(m.target).toLocaleString()} {m.unit}</small></div><div className="range-track" role="img" aria-label={`${m.label}: ${m.known ? Math.round(m.percent * 100) + '% of target' : 'macros missing'}`}><i className="range-zone" style={{left: `${.8 / 1.6 * 100}%`, width: `${(m.high - .8) / 1.6 * 100}%`}}/><i className="range-marker" style={{left: `${Math.min(98, m.percent / 1.6 * 100)}%`}}/></div><small>Range {round(m.target * .8)}–{round(m.target * m.high)} {m.unit} · {m.reward} XP</small></div>)}</div><p className="help-note">{balance.suggestion}</p></section>
}
/** A modal message with its own buttons, e.g. "Targets Updated" or "Record Updated". */
export function InfoDialog({ title, children, onClose, actions, closeLabel = 'Close' }: { title: string; children: ReactNode; onClose: () => void; actions?: ReactNode; closeLabel?: string }) {
  const ref = useRef<HTMLDialogElement>(null)
  useEffect(() => { const dialog = ref.current; dialog?.showModal(); return () => dialog?.close() }, [])
  return <dialog className="confirm-dialog" ref={ref} aria-labelledby="info-title" onCancel={onClose}><h2 id="info-title">{title}</h2><p>{children}</p><div className="two-actions">{actions}<button type="button" className="button secondary" autoFocus onClick={onClose}>{closeLabel}</button></div></dialog>
}
export function ConfirmDialog({ title, children, onClose, onConfirm }: { title: string; children: ReactNode; onClose: () => void; onConfirm: () => void }) {
  const ref = useRef<HTMLDialogElement>(null)
  useEffect(() => { const dialog = ref.current; dialog?.showModal(); return () => dialog?.close() }, [])
  return <dialog className="confirm-dialog" ref={ref} aria-labelledby="confirm-title" onCancel={onClose}><h2 id="confirm-title">{title}</h2><p>{children}</p><div className="two-actions"><button className="button secondary" autoFocus onClick={onClose}>Cancel</button><button className="button danger" onClick={onConfirm}>Delete entry</button></div></dialog>
}
