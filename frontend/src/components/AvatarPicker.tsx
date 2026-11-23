import { useEffect, useRef, useState, type KeyboardEvent, type PointerEvent } from 'react'
import { Lock, Pencil, Sparkles } from 'lucide-react'
import { Creature, EXPRESSIONS, TONES, paintSwatch, type Expression, type Paint, type Tone } from './Creature'
import { CreatureAvatar, defaultAvatar, formatAvatar, moodProps, parseAvatar, type AvatarPick } from './CreatureAvatar'
import {
  DIALS, DIAL_STEPS, EXPRESSION_LEVEL, FACE_CREATOR_LEVEL, LOOK_LEVEL, OWN_COLOUR_LEVEL, RAINBOW_LEVEL, TONE_LEVEL,
  dialsFromFace, levelNeeded, moodLevel, nextReward, paintLevel, type Mood,
} from './avatarRewards'
import { Button } from './UI'
import { useAppStore } from '../store/AppStore'

const EXPRESSION_NAMES: Record<Expression, string> = {
  calm: 'Calm', curious: 'Curious', surprised: 'Surprised', focused: 'Focused', excited: 'Excited',
  proud: 'Proud', tired: 'Tired', anxious: 'Anxious', sad: 'Sad', sleepy: 'Sleepy',
}
const TONE_NAMES: Record<Tone, string> = { yellow: 'Yellow', coral: 'Coral', pink: 'Pink', mint: 'Mint', blue: 'Blue', purple: 'Purple' }
// Lowest level first, so the unlocked options lead and the locked ones trail.
const MOODS = (Object.keys(EXPRESSIONS) as Expression[]).sort((a, b) => EXPRESSION_LEVEL[a] - EXPRESSION_LEVEL[b])
const PRESET_TONES = (Object.keys(TONES) as Tone[]).sort((a, b) => TONE_LEVEL[a] - TONE_LEVEL[b])

function lookWords({ x, y }: { x: number; y: number }) {
  if (Math.hypot(x, y) < 0.2) return 'Looking straight ahead'
  const v = y < -0.35 ? 'up' : y > 0.35 ? 'down' : ''
  const h = x < -0.35 ? 'left' : x > 0.35 ? 'right' : ''
  return `Looking ${[v, h].filter(Boolean).join(' and ')}`
}

/** The user's own creature avatar on Profile; tapping it opens the picker. */
export function AvatarPicker({ seed, name }: { seed: string; name: string }) {
  const { state } = useAppStore()
  const [open, setOpen] = useState(false)
  return (
    <>
      <button type="button" className="avatar-edit" onClick={() => setOpen(true)} aria-label="Change your profile picture">
        <CreatureAvatar seed={seed} avatar={state.profile.avatar} size={62} alt={`${name}'s creature`} />
        <span className="avatar-edit-badge" aria-hidden="true"><Pencil size={12} strokeWidth={2.6} /></span>
      </button>
      {open && <AvatarDialog seed={seed} onClose={() => setOpen(false)} />}
    </>
  )
}

function LockTag({ level }: { level: number }) {
  return <span className="avatar-lock"><Lock size={10} strokeWidth={2.8} aria-hidden="true" />Lv {level}</span>
}

function AvatarDialog({ seed, onClose }: { seed: string; onClose: () => void }) {
  const { state, saveAvatar } = useAppStore()
  const level = state.level
  // A saved picture above the level (after XP went down) stays as it is until the
  // user changes it; the picker then starts from the default face and offers only
  // what the level has.
  const [pick, setPick] = useState<AvatarPick>(() => {
    const saved = parseAvatar(state.profile.avatar, seed)
    return levelNeeded(saved, level) ? defaultAvatar(seed) : saved
  })
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState('')
  const dialog = useRef<HTMLDialogElement>(null)
  const pad = useRef<HTMLDivElement>(null)
  useEffect(() => {
    const node = dialog.current
    node?.showModal()
    return () => node?.close()
  }, [])

  const editFace = level >= FACE_CREATOR_LEVEL
  const editColour = level >= OWN_COLOUR_LEVEL
  const editLook = level >= LOOK_LEVEL
  const rainbowOpen = level >= RAINBOW_LEVEL
  const upcoming = nextReward(level)
  const lockedAt = levelNeeded(pick, level)

  const save = async (value: string | null) => {
    setBusy(true)
    setError('')
    try {
      await saveAvatar(value)
      onClose()
    } catch (e) {
      setError(e instanceof Error ? e.message : 'Your picture could not be saved. Please try again.')
      setBusy(false)
    }
  }

  // The look pad: drag or tap where the eyes should look; arrow keys nudge it.
  const aimAt = (e: PointerEvent<HTMLDivElement>) => {
    const box = pad.current?.getBoundingClientRect()
    if (!box) return
    const x = ((e.clientX - box.left) / box.width) * 2 - 1
    const y = ((e.clientY - box.top) / box.height) * 2 - 1
    const d = Math.hypot(x, y)
    setPick(p => ({ ...p, look: d > 1 ? { x: x / d, y: y / d } : { x, y } }))
  }
  const nudge = (e: KeyboardEvent<HTMLDivElement>) => {
    const step = { ArrowLeft: [-0.25, 0], ArrowRight: [0.25, 0], ArrowUp: [0, -0.25], ArrowDown: [0, 0.25] }[e.key]
    if (!step) return
    e.preventDefault()
    setPick(p => {
      const x = Math.max(-1, Math.min(1, p.look.x + step[0]))
      const y = Math.max(-1, Math.min(1, p.look.y + step[1]))
      const d = Math.hypot(x, y)
      return { ...p, look: d > 1 ? { x: x / d, y: y / d } : { x, y } }
    })
  }

  // The creator starts from whichever preset face is showing, so tweaking feels continuous.
  const startCreator = () => setPick(p => p.mood.kind === 'custom' ? p : {
    ...p, mood: { kind: 'custom', dials: dialsFromFace({ ...EXPRESSIONS[p.mood.expression] }) },
  })
  const setDial = (index: number, value: number) => setPick(p => {
    if (p.mood.kind !== 'custom') return p
    const dials = [...p.mood.dials]
    dials[index] = value
    return { ...p, mood: { kind: 'custom', dials } }
  })
  const customColour = pick.tone.startsWith('#') ? pick.tone : '#ffc83d'

  return (
    <dialog className="confirm-dialog avatar-dialog" ref={dialog} aria-label="Your profile picture" onCancel={onClose}>
      <h2>Your profile picture</h2>
      <p className="avatar-level">
        <Sparkles size={14} aria-hidden="true" /> Level {level}
        {upcoming ? <> · Level {upcoming.level} unlocks: {upcoming.text.charAt(0).toLowerCase() + upcoming.text.slice(1)}</> : <> · Everything unlocked</>}
      </p>
      <div className="avatar-dialog-preview">
        <Creature {...moodProps(pick.mood)} tone={pick.tone} look={pick.look} size={132} />
        <CreatureAvatar seed={seed} avatar={formatAvatar(pick)} size={62} alt="How it looks as your picture" />
      </div>

      <fieldset className="avatar-field">
        <legend>Mood</legend>
        <div className="avatar-moods">
          {MOODS.map(key => {
            const mood: Mood = { kind: 'preset', expression: key }
            const open = level >= moodLevel(mood)
            return (
              <button key={key} type="button" className="avatar-choice" aria-pressed={pick.mood.kind === 'preset' && pick.mood.expression === key} disabled={!open} aria-label={open ? undefined : `${EXPRESSION_NAMES[key]}, unlocks at level ${EXPRESSION_LEVEL[key]}`} onClick={() => setPick(p => ({ ...p, mood }))}>
                <Creature expression={key} tone={open ? pick.tone : '#c9c4bb'} size={40} still />
                {open ? <span>{EXPRESSION_NAMES[key]}</span> : <LockTag level={EXPRESSION_LEVEL[key]} />}
              </button>
            )
          })}
          <button type="button" className="avatar-choice" aria-pressed={pick.mood.kind === 'custom'} disabled={!editFace} aria-label={editFace ? undefined : `Create your own face, unlocks at level ${FACE_CREATOR_LEVEL}`} onClick={startCreator}>
            <span className="avatar-create" aria-hidden="true"><Pencil size={16} strokeWidth={2.6} /></span>
            {editFace ? <span>Create</span> : <LockTag level={FACE_CREATOR_LEVEL} />}
          </button>
        </div>
      </fieldset>

      {pick.mood.kind === 'custom' && editFace && (
        <fieldset className="avatar-field">
          <legend>Face creator</legend>
          <div className="avatar-dials">
            {DIALS.map((dial, i) => (
              <label key={dial.key}>
                <span>{dial.label}</span>
                <input type="range" min={0} max={DIAL_STEPS} step={1} value={pick.mood.kind === 'custom' ? pick.mood.dials[i] : 0} onChange={e => setDial(i, Number(e.target.value))} />
              </label>
            ))}
          </div>
        </fieldset>
      )}

      <fieldset className="avatar-field">
        <legend>Colour</legend>
        <div className="avatar-tones">
          {PRESET_TONES.map(key => {
            const open = level >= paintLevel(key)
            const label = open ? TONE_NAMES[key] : `${TONE_NAMES[key]}, unlocks at level ${TONE_LEVEL[key]}`
            return (
              <button key={key} type="button" className="avatar-tone" aria-pressed={pick.tone === key} disabled={!open} aria-label={label} title={label} style={{ background: TONES[key][0] }} onClick={() => setPick(p => ({ ...p, tone: key }))}>
                {!open && <Lock size={14} strokeWidth={2.6} aria-hidden="true" />}
              </button>
            )
          })}
          <label className="avatar-tone avatar-own" data-active={pick.tone.startsWith('#') || undefined} title={editColour ? 'Your own colour' : `Your own colour, unlocks at level ${OWN_COLOUR_LEVEL}`} style={{ background: editColour && pick.tone.startsWith('#') ? customColour : undefined }} data-disabled={!editColour || undefined}>
            {editColour
              ? <input type="color" aria-label="Your own colour" value={customColour} onChange={e => setPick(p => ({ ...p, tone: e.target.value.toLowerCase() as Paint }))} onClick={() => setPick(p => ({ ...p, tone: customColour as Paint }))} />
              : <Lock size={14} strokeWidth={2.6} aria-label={`Your own colour, unlocks at level ${OWN_COLOUR_LEVEL}`} />}
          </label>
          <button type="button" className="avatar-tone" aria-pressed={pick.tone === 'rainbow'} disabled={!rainbowOpen} aria-label={rainbowOpen ? 'Rainbow' : `Rainbow, unlocks at level ${RAINBOW_LEVEL}`} title={rainbowOpen ? 'Rainbow' : `Rainbow, unlocks at level ${RAINBOW_LEVEL}`} style={{ background: paintSwatch('rainbow') }} onClick={() => setPick(p => ({ ...p, tone: 'rainbow' }))}>
            {!rainbowOpen && <Lock size={14} strokeWidth={2.6} aria-hidden="true" />}
          </button>
        </div>
      </fieldset>

      <fieldset className="avatar-field">
        <legend>Eyes look {!editLook && <LockTag level={LOOK_LEVEL} />}</legend>
        <div className="avatar-look">
          <div
            ref={pad}
            className="look-pad"
            tabIndex={editLook ? 0 : -1}
            role="group"
            aria-label="Where the eyes look. Drag, or use the arrow keys."
            aria-describedby="look-words"
            aria-disabled={!editLook || undefined}
            onPointerDown={e => { if (!editLook) return; e.currentTarget.setPointerCapture(e.pointerId); aimAt(e) }}
            onPointerMove={e => { if (editLook && e.currentTarget.hasPointerCapture(e.pointerId)) aimAt(e) }}
            onKeyDown={e => { if (editLook) nudge(e) }}
          >
            <i style={{ left: `${(pick.look.x + 1) * 50}%`, top: `${(pick.look.y + 1) * 50}%` }} />
          </div>
          <div>
            <p id="look-words" aria-live="polite">{editLook ? lookWords(pick.look) : `Reach level ${LOOK_LEVEL} to choose where the eyes look.`}</p>
            {editLook && <button type="button" className="text-link" onClick={() => setPick(p => ({ ...p, look: { x: 0, y: 0 } }))}>Look ahead</button>}
          </div>
        </div>
      </fieldset>

      {lockedAt > 0 && <p className="form-error" role="alert">Reach level {lockedAt} to save this look.</p>}
      {error && <p className="form-error" role="alert">{error}</p>}
      <div className="two-actions">
        <Button variant="secondary" type="button" onClick={onClose} disabled={busy}>Cancel</Button>
        <Button type="button" onClick={() => void save(formatAvatar(pick))} disabled={busy || lockedAt > 0}>{busy ? 'Saving…' : 'Save'}</Button>
      </div>
      <button type="button" className="text-link avatar-reset" disabled={busy} onClick={() => { setPick(defaultAvatar(seed)); void save(null) }}>Use the default face</button>
    </dialog>
  )
}
