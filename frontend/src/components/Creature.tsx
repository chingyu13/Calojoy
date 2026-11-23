import { useEffect, useRef, useState, type RefObject } from 'react'
import '../creatures.css'
import { EXPRESSIONS, mountCreature, type Drive, type Expression, type Face, type Look, type Paint } from './creatureEngine'

export { EXPRESSIONS, RAINBOW, TONES, faceForMood, isPaint, mixFaces, paintSwatch } from './creatureEngine'
export type { Expression, Face, Look, Paint, Tone } from './creatureEngine'

/**
 * Calojoy's creature: the logo's C drawn thick enough to become a body, with a curved
 * bite on the right, a C curl on top and a face that does the talking. The design and
 * where each expression is used live in the dev kit at /creatures.html.
 */

const CENTER: Look = { x: 0, y: 0 }
/**
 * True only the first time `key` is seen on this device, so one-off moments
 * (a level-up, a failed streak) play once and then stay calm on later visits.
 */
export function usePlayOnce(key: string): boolean {
  const [first] = useState(() => {
    try {
      return window.localStorage.getItem(key) == null
    } catch {
      return false
    }
  })
  useEffect(() => {
    try {
      window.localStorage.setItem(key, '1')
    } catch {
      /* storage unavailable: just don't replay */
    }
  }, [key])
  return first
}

const WATCHED = 'a, button, input, select, textarea, label, [role="tab"]'
const TEXT_ENTRY = 'input, select, textarea'

/**
 * Points the eyes at whatever the user is touching: the field they are typing in
 * (held while it keeps focus) or the control under the pointer (a glance).
 */
function useGaze(ref: RefObject<Element>, enabled: boolean): Look {
  const [look, setLook] = useState<Look>(CENTER)
  useEffect(() => {
    if (!enabled) return
    let timer = 0
    const aim = (target: Element | null) => {
      const me = ref.current
      if (!target || !me) return false
      const a = me.getBoundingClientRect()
      const b = target.getBoundingClientRect()
      const dx = b.left + b.width / 2 - (a.left + a.width / 2)
      const dy = b.top + b.height / 2 - (a.top + a.height * 0.5)
      const d = Math.hypot(dx, dy) || 1
      const k = Math.min(1, d / 120) / d
      setLook({ x: dx * k, y: dy * k })
      return true
    }
    // Back to the field being typed in, else straight ahead.
    const settle = () => {
      const active = document.activeElement
      if (!(active instanceof Element && active.matches(TEXT_ENTRY) && aim(active))) setLook(CENTER)
    }
    const later = (ms: number) => {
      window.clearTimeout(timer)
      timer = window.setTimeout(settle, ms)
    }
    const onFocus = (e: FocusEvent) => {
      const el = e.target instanceof Element ? e.target.closest(WATCHED) : null
      if (aim(el) && !el?.matches(TEXT_ENTRY)) later(1600)
    }
    const onPointer = (e: PointerEvent) => {
      if (aim(e.target instanceof Element ? e.target.closest(WATCHED) : null)) later(1600)
    }
    const onBlur = () => later(80)
    document.addEventListener('focusin', onFocus)
    document.addEventListener('focusout', onBlur)
    document.addEventListener('pointerover', onPointer)
    document.addEventListener('pointerdown', onPointer)
    return () => {
      window.clearTimeout(timer)
      document.removeEventListener('focusin', onFocus)
      document.removeEventListener('focusout', onBlur)
      document.removeEventListener('pointerover', onPointer)
      document.removeEventListener('pointerdown', onPointer)
    }
  }, [ref, enabled])
  return look
}

export type CreatureProps = {
  expression?: Expression
  /** −1 … 1 blends sad … calm … excited; replaces `expression`'s face. */
  mood?: number
  /** Fine-tunes single face parts, e.g. `{ open: 0.03 }` to shut the eyes. */
  face?: Partial<Face>
  /** A preset tone, any "#rrggbb", or 'rainbow'. */
  tone?: Paint
  size?: number
  /** Points the eyes somewhere fixed (e.g. the tip of a progress ring). */
  look?: Look
  /** Eyes follow the field or button the user is using. Ignored when `look` is set. */
  watch?: boolean
  /** How much of the curl on top is drawn, 0 … 1. */
  curl?: number
  /** Spin the curl steadily while something is in progress. */
  spin?: boolean
  /** Hop, smile wide and flick the curl round. */
  celebrate?: boolean
  /** Timer face: breathing lids and pupils, a puff now and then; pair with `progress`. */
  breathe?: boolean
  progress?: number
  /** Freezes the motion and dims the creature (a paused timer). */
  paused?: boolean
  /** One settled frame, never animated (avatars and lists). */
  still?: boolean
  className?: string
  /** Accessible name; omit for decorative use. */
  label?: string
}

export function Creature({
  expression = 'calm',
  mood,
  face,
  tone = 'yellow',
  size = 100,
  look,
  watch = false,
  curl = 0.75,
  spin = false,
  celebrate = false,
  breathe = false,
  progress,
  paused = false,
  still = false,
  className = '',
  label,
}: CreatureProps) {
  const ref = useRef<SVGSVGElement>(null)
  const gaze = useGaze(ref, watch && !look && !still)
  const drive = useRef<Drive & { paused: boolean }>(null!)
  drive.current = { expression, mood, face, look: look ?? gaze, curl, spin, celebrate, breathe, progress, paused }
  const engine = useRef<ReturnType<typeof mountCreature> | null>(null)

  useEffect(() => {
    if (!ref.current || !(expression in EXPRESSIONS)) return
    engine.current = mountCreature(ref.current, () => drive.current, tone, still)
    return () => {
      engine.current?.destroy()
      engine.current = null
    }
    // The engine reads the latest props itself; only a new colour or mode rebuilds it.
  }, [tone, still])
  // Without animation the engine only draws when asked.
  useEffect(() => engine.current?.redraw())

  return (
    <svg
      ref={ref}
      className={`cj-creature ${paused ? 'cj-paused' : ''} ${className}`}
      viewBox="0 0 200 200"
      width={size}
      height={size}
      role={label ? 'img' : undefined}
      aria-label={label}
      aria-hidden={label ? undefined : true}
      focusable="false"
    />
  )
}
