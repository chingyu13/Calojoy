import { Creature, EXPRESSIONS, isPaint, type Expression, type Face, type Look, type Paint } from './Creature'
import { decodeDials, faceFromDials, formatMood, type Mood } from './avatarRewards'

/** A profile picture: which face, which colour, and where the eyes look. */
export type AvatarPick = { mood: Mood; tone: Paint; look: Look }

function hashSeed(seed: string): number {
  let h = 2166136261
  for (let i = 0; i < seed.length; i += 1) {
    h ^= seed.charCodeAt(i)
    h = Math.imul(h, 16777619)
  }
  return h >>> 0
}

/** Until someone picks their own: yellow, calm or curious (fixed per person), looking ahead. */
export function defaultAvatar(seed: string): AvatarPick {
  const expression = hashSeed(seed.trim().toLowerCase() || 'calojoy') % 2 ? 'curious' : 'calm'
  return { mood: { kind: 'preset', expression }, tone: 'yellow', look: { x: 0, y: 0 } }
}

// `+ 0` turns -0 into 0, so "looking ahead" always formats as "0,0".
const clampLook = (n: number) => Math.round(Math.max(-1, Math.min(1, n)) * 100) / 100 + 0

function parseMood(text: string): Mood | null {
  if (text in EXPRESSIONS) return { kind: 'preset', expression: text as Expression }
  const dials = text.startsWith('x') ? decodeDials(text.slice(1)) : null
  return dials ? { kind: 'custom', dials } : null
}

/**
 * Reads the stored "mood:tone:x,y" (see AvatarRequest.java); anything else is the default.
 * mood is a preset name or "x" + 8 dial digits; tone is a preset, "#rrggbb" or "rainbow".
 */
export function parseAvatar(value: string | null | undefined, seed: string): AvatarPick {
  const [moodText, tone, look] = (value ?? '').split(':')
  const [x, y] = (look ?? '').split(',').map(Number)
  const mood = parseMood(moodText ?? '')
  if (!mood || !isPaint(tone ?? '') || !Number.isFinite(x) || !Number.isFinite(y)) return defaultAvatar(seed)
  return { mood, tone: tone.toLowerCase() as Paint, look: { x: clampLook(x), y: clampLook(y) } }
}

export function formatAvatar(pick: AvatarPick): string {
  return `${formatMood(pick.mood)}:${pick.tone}:${clampLook(pick.look.x)},${clampLook(pick.look.y)}`
}

/** Props that draw a mood on a <Creature>. */
export function moodProps(mood: Mood): { expression: Expression; face?: Face } {
  return mood.kind === 'preset' ? { expression: mood.expression } : { expression: 'calm', face: faceFromDials(mood.dials) }
}

export function CreatureAvatar({
  seed,
  avatar,
  size = 62,
  className = '',
  alt = '',
}: {
  seed: string
  /** The person's saved pick; null or missing shows their default face. */
  avatar?: string | null
  size?: number
  className?: string
  alt?: string
}) {
  const pick = parseAvatar(avatar, seed)
  return (
    <div className={`avatar creature-avatar ${className}`} style={{ width: size, height: size }}>
      <Creature {...moodProps(pick.mood)} tone={pick.tone} look={pick.look} size={size} still label={alt || undefined} />
    </div>
  )
}
