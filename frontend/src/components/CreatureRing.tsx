import { useEffect, useRef, type CSSProperties } from 'react'
import { Creature, TONES, type CreatureProps, type Tone } from './Creature'

const R = 90
const C = 2 * Math.PI * R

/**
 * A progress ring with the creature inside it. Its eyes stay on the dot at the end
 * of the arc, so it looks like it is keeping an eye on its own progress.
 */
export function CreatureRing({
  fraction,
  size = 200,
  label,
  className = '',
  tone = 'yellow',
  ...creature
}: Omit<CreatureProps, 'look' | 'watch' | 'size' | 'label' | 'progress' | 'tone'> & {
  /** Ring and body colour; presets only, since the ring needs one solid colour. */
  tone?: Tone
  /** 0…1, clockwise from the top. */
  fraction: number
  size?: number
  /** Accessible name; when set the ring is announced as a progress bar. */
  label?: string
}) {
  const f = Math.min(1, Math.max(0, fraction))
  // A wrap-around (59 s → 0 s, or a new phase) snaps instead of sweeping backwards.
  const previous = useRef(f)
  const snap = Math.abs(f - previous.current) > 0.5
  useEffect(() => {
    previous.current = f
  })
  const angle = f * 360
  const rad = ((angle - 90) * Math.PI) / 180
  return (
    <div
      className={`creature-ring ${snap ? 'snap' : ''} ${className}`}
      style={{ width: size, height: size, '--ring': TONES[tone][0] } as CSSProperties}
      role={label ? 'progressbar' : undefined}
      aria-label={label}
      aria-valuenow={label ? Math.round(f * 100) : undefined}
      aria-valuemin={label ? 0 : undefined}
      aria-valuemax={label ? 100 : undefined}
      aria-hidden={label ? undefined : true}
    >
      <svg className="creature-ring-svg" viewBox="0 0 200 200">
        <circle className="creature-ring-track" cx={100} cy={100} r={R} />
        <circle className="creature-ring-arc" cx={100} cy={100} r={R} transform="rotate(-90 100 100)" strokeDasharray={C} strokeDashoffset={C * (1 - f)} />
        <g className="creature-ring-tip" style={{ transform: `rotate(${angle}deg)` }}>
          <circle cx={100} cy={100 - R} r={9} />
        </g>
      </svg>
      <Creature {...creature} tone={tone} size={Math.round(size * 0.7)} progress={f} look={{ x: Math.cos(rad), y: Math.sin(rad) }} />
    </div>
  )
}
