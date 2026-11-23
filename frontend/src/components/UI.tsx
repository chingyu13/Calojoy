import type { ButtonHTMLAttributes, InputHTMLAttributes, ReactNode, SelectHTMLAttributes } from 'react'
import { ArrowLeft } from 'lucide-react'
import { useNavigate } from 'react-router-dom'

export function PageHeader({ title, subtitle, back = false, action }: {
  title: string
  subtitle?: string
  back?: boolean
  action?: ReactNode
}) {
  const navigate = useNavigate()
  return (
    <header className="page-header">
      <div className="title-row">
        {back && (
          <button className="icon-button back-button" onClick={() => navigate(-1)} aria-label="Go back">
            <ArrowLeft size={23} />
          </button>
        )}
        <h1>{title}</h1>
        {action && <div className="header-action">{action}</div>}
      </div>
      {subtitle && <p>{subtitle}</p>}
    </header>
  )
}

export function Button({ variant = 'primary', wide = true, className = '', children, ...props }: ButtonHTMLAttributes<HTMLButtonElement> & {
  variant?: 'primary' | 'secondary' | 'ghost' | 'danger'
  wide?: boolean
}) {
  return (
    <button className={`button ${variant} ${wide ? 'wide' : ''} ${className}`} {...props}>
      {children}
    </button>
  )
}

export function Field({ label, hint, ...props }: InputHTMLAttributes<HTMLInputElement> & { label: string; hint?: string }) {
  return (
    <label className="field">
      <span>{label}</span>
      <input {...props} />
      {hint && <small>{hint}</small>}
    </label>
  )
}

export function SelectField({ label, hint, children, ...props }: SelectHTMLAttributes<HTMLSelectElement> & { label: string; hint?: string }) {
  return (
    <label className="field">
      <span>{label}</span>
      <select {...props}>{children}</select>
      {hint && <small>{hint}</small>}
    </label>
  )
}

export function ProgressRing({ value, label }: { value: number; label: string }) {
  const radius = 48
  const circumference = 2 * Math.PI * radius
  return (
    <div className="progress-ring" aria-label={`${value}% ${label}`}>
      <svg viewBox="0 0 112 112">
        <circle className="ring-track" cx="56" cy="56" r={radius} />
        <circle
          className="ring-value"
          cx="56"
          cy="56"
          r={radius}
          strokeDasharray={circumference}
          strokeDashoffset={circumference * (1 - value / 100)}
        />
      </svg>
      <div><strong>{value}%</strong><span>{label}</span></div>
    </div>
  )
}

export function SummaryRow({ label, value, strong = false }: { label: string; value: ReactNode; strong?: boolean }) {
  return (
    <div className={`summary-row ${strong ? 'strong' : ''}`}>
      <span>{label}</span><b>{value}</b>
    </div>
  )
}
