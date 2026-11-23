/**
 * Profile-picture options unlocked by level (docs/business_logic/7_Level.md).
 * The backend checks the same table in AvatarRules.java, so keep both in step.
 */
import { EXPRESSIONS, TONES, type Expression, type Face, type Look, type Paint, type Tone } from './creatureEngine'

export const EXPRESSION_LEVEL: Record<Expression, number> = {
  calm: 1, curious: 1, excited: 1,
  proud: 3, surprised: 3,
  focused: 4, tired: 4, anxious: 4, sad: 4, sleepy: 4,
}
export const TONE_LEVEL: Record<Tone, number> = { yellow: 1, coral: 2, mint: 2, pink: 4, blue: 4, purple: 4 }
export const FACE_CREATOR_LEVEL = 4
export const OWN_COLOUR_LEVEL = 5
export const LOOK_LEVEL = 5
export const RAINBOW_LEVEL = 6

/** What each level adds, for the level-up popup and the picker. */
export const LEVEL_REWARDS: { level: number; text: string }[] = [
  { level: 2, text: 'Two new colours: Coral and Mint' },
  { level: 3, text: 'Two new moods: Proud and Surprised' },
  { level: 4, text: 'Every colour and mood, plus the face creator' },
  { level: 5, text: 'Mix your own colour and choose where the eyes look' },
  { level: 6, text: 'The rainbow creature' },
]

export function rewardsBetween(from: number, to: number) {
  return LEVEL_REWARDS.filter(reward => reward.level > from && reward.level <= to)
}

export function nextReward(level: number) {
  return LEVEL_REWARDS.find(reward => reward.level > level) ?? null
}

/**
 * The face creator's dials. Each is stored as one base-36 digit (0…z = 36 steps),
 * so a whole custom face is 8 characters and fits the 40-character avatar column.
 */
export const DIALS = [
  { key: 'open', label: 'Eyes open', min: 0.05, max: 1 },
  { key: 'tilt', label: 'Brows', min: -15, max: 17 },
  { key: 'pupil', label: 'Pupils', min: 0.5, max: 1.25 },
  { key: 'sparkle', label: 'Sparkle', min: 0, max: 1 },
  { key: 'curve', label: 'Smile', min: -1, max: 1 },
  { key: 'mopen', label: 'Mouth open', min: 0, max: 0.6 },
  { key: 'mw', label: 'Mouth width', min: 0.2, max: 1 },
  { key: 'smirk', label: 'Smirk', min: -0.3, max: 1.2 },
] as const satisfies readonly { key: keyof Face; label: string; min: number; max: number }[]

export const DIAL_STEPS = 35

/** 8 base-36 digits, one per dial. */
export type Dials = number[]

export function dialsFromFace(face: Face): Dials {
  return DIALS.map(({ key, min, max }) => Math.round(Math.max(0, Math.min(1, (face[key] - min) / (max - min))) * DIAL_STEPS))
}

export function faceFromDials(dials: Dials): Face {
  const face: Face = { ...EXPRESSIONS.calm, squint: 0, round: 0, soft: 0, sweat: 0, melt: 0 }
  DIALS.forEach(({ key, min, max }, i) => { face[key] = min + ((dials[i] ?? 0) / DIAL_STEPS) * (max - min) })
  return face
}

export const encodeDials = (dials: Dials) => dials.map(d => d.toString(36)).join('')
export function decodeDials(text: string): Dials | null {
  if (!/^[0-9a-z]{8}$/.test(text)) return null
  const dials = [...text].map(c => parseInt(c, 36))
  return dials.every(d => d <= DIAL_STEPS) ? dials : null
}

/** A mood: one of the presets, or a face built in the creator. */
export type Mood = { kind: 'preset'; expression: Expression } | { kind: 'custom'; dials: Dials }

export const moodLevel = (mood: Mood) => (mood.kind === 'custom' ? FACE_CREATOR_LEVEL : EXPRESSION_LEVEL[mood.expression])
export const paintLevel = (paint: Paint) =>
  paint === 'rainbow' ? RAINBOW_LEVEL : paint in TONES ? TONE_LEVEL[paint as Tone] : OWN_COLOUR_LEVEL
export const lookLevel = (look: Look) => (look.x === 0 && look.y === 0 ? 1 : LOOK_LEVEL)

export const formatMood = (mood: Mood) => (mood.kind === 'preset' ? mood.expression : `x${encodeDials(mood.dials)}`)

/** The level a pick needs, when that is above `level`; otherwise 0. Same rule as AvatarRules.java. */
export function levelNeeded(pick: { mood: Mood; tone: Paint; look: Look }, level: number) {
  const needed = Math.max(moodLevel(pick.mood), paintLevel(pick.tone), lookLevel(pick.look))
  return needed > level ? needed : 0
}
