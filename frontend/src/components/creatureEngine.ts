/**
 * Draws and animates the Calojoy creature inside an <svg viewBox="0 0 200 200">.
 *
 * The body is the logo's C drawn so thick the hole closes, leaving a curved bite on
 * the right; a small C curl sits on top. Every frame the creature eases toward a
 * target built from its expression and what it is doing, so changes always glide.
 * Attributes are set directly on the SVG nodes (no React re-render per frame).
 */

const NS = 'http://www.w3.org/2000/svg'
const INK = '#20170F'
const SWEAT = '#7CC8FF'

/** Body colour and the one-step-darker shade used for the feet. */
export const TONES = {
  yellow: ['#FFC83D', '#F2B53A'],
  coral: ['#FF8A6B', '#F07254'],
  pink: ['#FF8FB8', '#F2739F'],
  mint: ['#6FD3C7', '#55BFB2'],
  blue: ['#7FA2E6', '#6489D6'],
  purple: ['#A99BDA', '#9082CB'],
} as const
export type Tone = keyof typeof TONES

/** What the body is painted with: a preset tone, any "#rrggbb", or the rainbow. */
export type Paint = Tone | 'rainbow' | `#${string}`

export const RAINBOW = ['#FF6B6B', '#FFB347', '#FFE066', '#6FD3A0', '#6FB7FF', '#A99BDA'] as const

const isHex = (value: string): value is `#${string}` => /^#[0-9a-fA-F]{6}$/.test(value)

export function isPaint(value: string): value is Paint {
  return value in TONES || value === 'rainbow' || isHex(value)
}

/** The same colour a step darker, for the feet. */
function darken(hex: string) {
  const n = parseInt(hex.slice(1), 16)
  const ch = (shift: number) => Math.round(((n >> shift) & 255) * 0.92).toString(16).padStart(2, '0')
  return `#${ch(16)}${ch(8)}${ch(0)}`
}

/** A CSS background that previews a paint (swatches, rings). */
export function paintSwatch(paint: Paint): string {
  if (paint === 'rainbow') return `linear-gradient(135deg, ${RAINBOW.join(', ')})`
  return isHex(paint) ? paint : TONES[paint][0]
}

/**
 * open = top lid (1 open … 0 shut), tilt = lid angle (+ worried, − cross), squint = lower lid,
 * pupil = pupil scale, sparkle = highlight, curve = mouth (−1 frown … 1 smile), mopen = mouth
 * open, mw = mouth width, round = top lip arches too (an O), soft = plain pink mouth,
 * smirk = the logo's j (right corner higher), sweat = drips down the bite, melt = slumps into a puddle.
 */
export type Face = {
  open: number; tilt: number; squint: number; pupil: number; sparkle: number
  curve: number; mopen: number; mw: number; round: number; soft: number; smirk: number
  sweat: number; melt: number
}

export const EXPRESSIONS = {
  calm: { open: 1, tilt: 0, squint: 0, pupil: 1, sparkle: 0, curve: 0.45, mopen: 0, mw: 0.75, round: 0, soft: 0, smirk: 0.7, sweat: 0, melt: 0 },
  curious: { open: 1, tilt: -3, squint: 0, pupil: 1.18, sparkle: 1, curve: 0.05, mopen: 0.24, mw: 0.176, round: 1, soft: 1, smirk: 0, sweat: 0, melt: 0 },
  surprised: { open: 1, tilt: 0, squint: 0, pupil: 0.52, sparkle: 0, curve: 0, mopen: 0.55, mw: 0.32, round: 1, soft: 0, smirk: 0, sweat: 0, melt: 0 },
  focused: { open: 0.5, tilt: -10, squint: 0.15, pupil: 0.95, sparkle: 0, curve: 0, mopen: 0, mw: 0.6, round: 0, soft: 0, smirk: 0.15, sweat: 0, melt: 0 },
  excited: { open: 1, tilt: 0, squint: 0, pupil: 1.22, sparkle: 1, curve: 1, mopen: 0.39, mw: 0.9, round: 0, soft: 0, smirk: 0.15, sweat: 0, melt: 0 },
  proud: { open: 0.48, tilt: -4, squint: 0.42, pupil: 0.95, sparkle: 0, curve: 0.85, mopen: 0, mw: 0.95, round: 0, soft: 0, smirk: 1.2, sweat: 0, melt: 0 },
  tired: { open: 0.36, tilt: 9, squint: 0.1, pupil: 0.9, sparkle: 0, curve: -0.15, mopen: 0.55, mw: 0.45, round: 0, soft: 0, smirk: 0, sweat: 0, melt: 1 },
  anxious: { open: 0.86, tilt: 17, squint: 0, pupil: 0.72, sparkle: 0, curve: -0.45, mopen: 0.12, mw: 0.85, round: 0, soft: 0, smirk: -0.3, sweat: 1, melt: 0 },
  sad: { open: 0.74, tilt: 15, squint: 0, pupil: 1, sparkle: 1, curve: -1, mopen: 0, mw: 0.8, round: 0, soft: 0, smirk: 0, sweat: 0, melt: 0 },
  sleepy: { open: 0.03, tilt: 0, squint: 0.12, pupil: 1, sparkle: 0, curve: 0.2, mopen: 0.12, mw: 0.4, round: 0, soft: 0, smirk: 0, sweat: 0, melt: 0 },
} satisfies Record<string, Face>
export type Expression = keyof typeof EXPRESSIONS

export function mixFaces(a: Face, b: Face, k: number): Face {
  const out = { ...a }
  for (const key of Object.keys(a) as (keyof Face)[]) out[key] = a[key] + (b[key] - a[key]) * k
  return out
}

/** −1 … 1 → sad … calm … excited, for faces that carry a value (e.g. today's progress). */
export function faceForMood(mood: number): Face {
  const m = Math.max(-1, Math.min(1, mood))
  return m < 0 ? mixFaces(EXPRESSIONS.calm, EXPRESSIONS.sad, -m) : mixFaces(EXPRESSIONS.calm, EXPRESSIONS.excited, m)
}

export type Look = { x: number; y: number }

/** What the creature should be doing; read fresh every frame. */
export type Drive = {
  expression: Expression
  /** Replaces the expression's face with a mood blend. */
  mood?: number
  /** Fine-tunes single face parts on top of the expression. */
  face?: Partial<Face>
  /** Where the pupils point (−1 … 1); the head turns half as far. */
  look: Look
  /** How much of the curl is drawn, 0 … 1. */
  curl: number
  /** Spin the curl at a steady speed (something is in progress). */
  spin: boolean
  /** Hop with a big smile and flick the curl round (just logged, level up…). */
  celebrate: boolean
  /** Timer face: lids and pupils breathe, a puff every few seconds, wide eyes near the end. */
  breathe: boolean
  /** 0 … 1 progress for `breathe` (eyes widen near 1, a cheer when it wraps to 0). */
  progress?: number
}

const NOTCH = 0.35
const RT = 62
const CX = 100
const CY = 110
const BITE_DIR = -14
const RC = 11
const CC = 2 * Math.PI * RC

const biteRadius = (size: number) => 20 + size * 34

function notchPath(size: number) {
  const rb = biteRadius(size)
  // A closed bite (the sleepy bean) is a plain circle.
  if (rb < 2) return `M${CX - RT} ${CY}A${RT} ${RT} 0 1 1 ${CX + RT} ${CY}A${RT} ${RT} 0 1 1 ${CX - RT} ${CY}Z`
  const d = RT + rb * 0.3
  const x = (d * d + RT * RT - rb * rb) / (2 * d)
  const y = Math.sqrt(Math.max(0, RT * RT - x * x))
  return `M${pt(x, y)} A${RT} ${RT} 0 1 1 ${pt(x, -y)} A${rb} ${rb} 0 0 0 ${pt(x, y)} Z`
}

function rotate(px: number, py: number): [number, number] {
  const a = (BITE_DIR * Math.PI) / 180
  return [CX + px * Math.cos(a) - py * Math.sin(a), CY + px * Math.sin(a) + py * Math.cos(a)]
}
function pt(px: number, py: number) {
  const [x, y] = rotate(px, py)
  return `${x.toFixed(2)} ${y.toFixed(2)}`
}
/** A point on the bite circle at angle `deg` (around the bite's centre), radius r. */
function bitePoint(size: number, deg: number, r: number): [number, number] {
  const d = RT + biteRadius(size) * 0.3
  const th = (deg * Math.PI) / 180
  return rotate(d + Math.cos(th) * r, Math.sin(th) * r)
}
/** The bite's lips as angles around its centre: upper (negative) and lower. */
function biteLips(size: number) {
  const rb = biteRadius(size)
  const d = RT + rb * 0.3
  const x = (d * d + RT * RT - rb * rb) / (2 * d)
  const y = Math.sqrt(Math.max(0, RT * RT - x * x))
  const lo = (Math.atan2(y, x - d) * 180) / Math.PI
  return { rb, up: -lo, lo }
}

type Pose = Face & {
  px: number; py: number; lx: number; ly: number
  bite: number; bean: number; curl: number; curlRot: number; droop: number
  hop: number; squash: number; blink: number
}

let uid = 0

function el<K extends keyof SVGElementTagNameMap>(tag: K, attrs: Record<string, string | number>, parent: Element) {
  const node = document.createElementNS(NS, tag)
  for (const key in attrs) node.setAttribute(key, String(attrs[key]))
  parent.appendChild(node)
  return node
}

/**
 * Fill values for the body, feet and eyelids. The rainbow is one diagonal gradient
 * across the whole creature; the lids sit inside the face group (moved and scaled
 * by 1.28), so they get the same gradient mapped into face coordinates and line up
 * with the body behind them.
 */
function paintFills(root: SVGGElement, paint: Paint) {
  if (paint !== 'rainbow') {
    const [body, shade] = isHex(paint) ? [paint, darken(paint)] : TONES[paint in TONES ? paint : 'yellow']
    return { body, shade, lid: body }
  }
  const defs = el('defs', {}, root)
  const gradient = (x1: number, y1: number, x2: number, y2: number) => {
    const id = `cj-rainbow-${uid++}`
    const g = el('linearGradient', { id, gradientUnits: 'userSpaceOnUse', x1, y1, x2, y2 }, defs)
    RAINBOW.forEach((color, i) => el('stop', { offset: i / (RAINBOW.length - 1), 'stop-color': color }, g))
    return `url(#${id})`
  }
  const face = (x: number, y: number): [number, number] => [(x - 86) / 1.28, (y - 106) / 1.28]
  const body = gradient(40, 30, 160, 190)
  return { body, shade: body, lid: gradient(...face(40, 30), ...face(160, 190)) }
}

function build(svg: SVGSVGElement, paint: Paint) {
  // Each creature blinks on its own beat, and never on its first frame.
  const blinkPhase = 1 + Math.random() * 3
  const root = el('g', {}, svg)
  const { body, shade, lid } = paintFills(root, paint)
  const feet = el('g', { fill: shade }, root)
  el('ellipse', { cx: 80, cy: 180, rx: 15, ry: 8 }, feet)
  el('ellipse', { cx: 122, cy: 180, rx: 15, ry: 8 }, feet)
  const puddle = el('g', { fill: body }, root)
  const pool = el('ellipse', { cx: 100, cy: 178 }, puddle)
  const drops = ([[44, 187, 7], [158, 189, 5.5], [170, 184, 3.5]] as const).map(([cx, cy, r]) => ({ node: el('circle', { cx, cy }, puddle), r }))
  const bodyG = el('g', {}, root)
  const curlG = el('g', {}, bodyG)
  el('path', { d: 'M96 44C96 34 97 30 99 26', fill: 'none', stroke: body, 'stroke-width': 7, 'stroke-linecap': 'round' }, curlG)
  const curl = el('circle', { cx: 102, cy: 15, r: RC, fill: 'none', stroke: body, 'stroke-width': 8, 'stroke-linecap': 'round' }, curlG)
  const shape = el('path', { fill: body, stroke: body, 'stroke-width': 20, 'stroke-linejoin': 'round' }, bodyG)

  // Face: white eyes with the logo's oval pupils, body-coloured lids, a bending mouth.
  const face = el('g', {}, bodyG)
  const eyes = ([[-15, -8, -1], [15, -10, 1]] as const).map(([ex, ey, side]) => {
    const id = `cj-eye-${uid++}`
    const clip = el('clipPath', { id }, face)
    el('ellipse', { cx: ex, cy: ey, rx: 10.5, ry: 13 }, clip)
    const eye = el('g', { 'clip-path': `url(#${id})` }, face)
    // The white is a touch larger than its clip so no white fringe shows round a shut lid.
    el('ellipse', { cx: ex, cy: ey, rx: 12, ry: 14.5, fill: '#fff' }, eye)
    const pupil = el('ellipse', { fill: INK }, eye)
    const glint = el('circle', { r: 2.3, fill: '#fff' }, eye)
    const top = el('rect', { x: ex - 18, width: 36, height: 44, fill: lid }, eye)
    const low = el('ellipse', { cx: ex, rx: 16, ry: 13, fill: lid }, eye)
    const lash = el('path', { fill: 'none', stroke: INK, 'stroke-width': 3.6, 'stroke-linecap': 'round' }, face)
    return { ex, ey, side, pupil, glint, top, low, lash }
  })
  const mouthId = `cj-mouth-${uid++}`
  const mouthClip = el('path', {}, el('clipPath', { id: mouthId }, face))
  const mouth = el('path', { fill: INK, stroke: INK, 'stroke-width': 5, 'stroke-linejoin': 'round', 'stroke-linecap': 'round' }, face)
  const tongue = el('ellipse', { rx: 9, ry: 6, fill: '#FF7F8E' }, el('g', { 'clip-path': `url(#${mouthId})` }, face))
  const softMouth = el('path', { fill: '#F0607A', stroke: '#F0607A', 'stroke-width': 5, 'stroke-linejoin': 'round' }, face)
  const sweat = el('path', { d: 'M0 -10C3 -5 6 -1.5 6 2C6 5.3 3.3 8 0 8C-3.3 8 -6 5.3 -6 2C-6 -1.5 -3 -5 0 -10Z', fill: SWEAT }, bodyG)
  const splat = el('ellipse', { rx: 10, ry: 2.6, fill: SWEAT }, root)

  const opacity = (node: SVGElement, value: number) => { node.style.opacity = String(Math.max(0, Math.min(1, value))) }

  return {
    root,
    draw(p: Pose, t: number, still: boolean) {
      shape.setAttribute('d', notchPath(p.bite))

      // Sweat beads at the bite's upper lip, runs down its curve, drops off the lower lip
      // and splashes on the ground, then the next one forms.
      if (p.sweat > 0.01 && p.bite > -0.4) {
        const ph = still ? 0.4 : (t % 2.8) / 2.8
        const lips = biteLips(p.bite)
        const r = lips.rb - 7
        const span = 360 - (lips.lo - lips.up)
        let x: number, y: number, scale = 1, drop = p.sweat, splash = 0
        if (ph < 0.6) {
          const k = ph < 0.12 ? 0 : ((ph - 0.12) / 0.48) ** 1.6
          ;[x, y] = bitePoint(p.bite, lips.up - k * span, r)
          scale = ph < 0.12 ? ph / 0.12 : 1
        } else {
          const [lx, ly] = bitePoint(p.bite, lips.lo, r)
          const k = Math.min(1, (ph - 0.6) / 0.22)
          x = lx
          y = ly + (186 - ly) * k * k
          if (ph > 0.82) { drop = 0; splash = 1 - (ph - 0.82) / 0.18 }
        }
        sweat.setAttribute('transform', `translate(${x.toFixed(1)} ${y.toFixed(1)}) scale(${scale.toFixed(2)})`)
        opacity(sweat, drop)
        splat.setAttribute('cx', bitePoint(p.bite, lips.lo, r)[0].toFixed(1))
        splat.setAttribute('cy', '187')
        splat.setAttribute('rx', (4 + (1 - splash) * 8).toFixed(1))
        opacity(splat, p.sweat * splash)
      } else {
        opacity(sweat, 0)
        opacity(splat, 0)
      }

      curl.setAttribute('stroke-dasharray', `${(p.curl * CC).toFixed(1)} ${CC.toFixed(1)}`)
      curl.setAttribute('transform', `rotate(${p.curlRot.toFixed(1)} 102 15)`)
      face.setAttribute('transform', `translate(${(86 + p.lx * 7).toFixed(1)} ${(106 + p.ly * 6).toFixed(1)}) scale(1.28)`)

      // Melting: wider and flatter, sinking into a spreading puddle that hides the feet.
      const m = p.melt
      const ooze = still ? 0 : Math.sin(t * 1.1) * 3 * m
      const sx = (1 + 0.16 * m) * (1 - 0.07 * p.bean)
      const sy = p.squash * (1 - 0.24 * m) * (1 + 0.09 * p.bean)
      bodyG.setAttribute('transform', `translate(${(100 * (1 - sx)).toFixed(2)} ${(p.hop + 182 * (1 - sy)).toFixed(2)}) scale(${sx.toFixed(3)} ${sy.toFixed(3)})`)
      pool.setAttribute('rx', ((64 + 28 * m + ooze) * Math.min(1, m * 3)).toFixed(1))
      pool.setAttribute('ry', (16 * m).toFixed(1))
      for (const drop of drops) drop.node.setAttribute('r', (drop.r * m).toFixed(1))
      opacity(feet, 1 - m)
      curlG.setAttribute('transform', `rotate(${(p.droop + 30 * m).toFixed(1)} 96 44)`)

      const blink = p.blink > 0.5 && !still && (t + blinkPhase) % 4.3 < 0.13 ? 0.04 : 1
      const open = Math.min(p.open, blink)
      for (const e of eyes) {
        const px = e.ex + p.px * 4.4
        const py = e.ey + p.py * 4.6
        e.pupil.setAttribute('cx', px.toFixed(2))
        e.pupil.setAttribute('cy', py.toFixed(2))
        e.pupil.setAttribute('rx', (5.8 * p.pupil).toFixed(2))
        e.pupil.setAttribute('ry', (7.6 * p.pupil).toFixed(2))
        e.glint.setAttribute('cx', (px - 2.2 * p.pupil).toFixed(2))
        e.glint.setAttribute('cy', (py - 3.6 * p.pupil).toFixed(2))
        opacity(e.glint, p.sparkle)
        const lidY = e.ey - 13 + (1 - open) * 26
        e.top.setAttribute('y', (lidY - 44).toFixed(2))
        e.top.setAttribute('transform', `rotate(${(e.side * p.tilt).toFixed(2)} ${e.ex} ${lidY.toFixed(2)})`)
        e.low.setAttribute('cy', (e.ey + 26 - p.squint * 17).toFixed(2))
        // Once the lid is nearly shut, a lash line keeps the eye readable.
        const ly = Math.min(lidY, e.ey + 6)
        e.lash.setAttribute('d', `M${e.ex - 10} ${(ly - 1).toFixed(2)}Q${e.ex} ${(ly + 6).toFixed(2)} ${e.ex + 10} ${(ly - 1).toFixed(2)}`)
        opacity(e.lash, (0.22 - open) / 0.14)
      }

      // Cubic lips give a round bowl when open; `round` arches the top lip too, for an O.
      const w = 13 * p.mw
      const cornerL = 17 - p.curve * 5.5
      const cornerR = cornerL - p.smirk * 6
      const up = 17 + p.curve * 2.5 - p.round * p.mopen * 14
      const low = 17 + p.curve * 2.5 + Math.max(0, p.curve) * 8 + p.mopen * 26
      const d = `M${-w} ${cornerL}C${-w * 0.55} ${up} ${w * 0.55} ${up} ${w} ${cornerR}C${w * 0.95} ${low} ${-w * 0.95} ${low} ${-w} ${cornerL}Z`
      mouth.setAttribute('d', d)
      mouthClip.setAttribute('d', d)
      softMouth.setAttribute('d', d)
      opacity(softMouth, p.soft)
      tongue.setAttribute('cx', '1')
      tongue.setAttribute('cy', (0.75 * low + 0.125 * (cornerL + cornerR)).toFixed(2))
      opacity(tongue, p.mopen > 0.4 && p.round < 0.5 ? 1 : 0)
    },
  }
}

/** The pose the creature is easing toward at time t (seconds). */
function target(drive: Drive, t: number, still: boolean, cheer: boolean): Pose {
  const wobble = still ? 0 : 1
  let face: Face = drive.mood != null ? faceForMood(drive.mood) : { ...EXPRESSIONS[drive.expression] }
  const pose: Pose = {
    ...face,
    px: drive.look.x, py: drive.look.y, lx: drive.look.x * 0.5, ly: drive.look.y * 0.5,
    bite: NOTCH + Math.sin(t * 2) * 0.02 * wobble, bean: 0,
    curl: drive.curl, curlRot: 40, droop: Math.sin(t * 2) * 4 * wobble,
    hop: 0, squash: 1 + Math.sin(t * 2) * 0.01 * wobble, blink: 1,
  }

  if (drive.breathe && !still) {
    const progress = drive.progress ?? 0
    face = { ...face, open: 0.8 + Math.sin(t * 0.8) * 0.12, tilt: -6, pupil: 0.9 + Math.sin(t * 1.3) * 0.12 }
    if (progress > 0.85) face = mixFaces(face, { ...EXPRESSIONS.surprised, pupil: 1.05, mopen: 0, curve: 0.1, mw: 0.5, round: 0 }, (progress - 0.85) / 0.15)
    if (t % 5 < 0.75) face = { ...face, mopen: 0.32, round: 1, mw: 0.36, curve: 0 }
    if (cheer) face = { ...EXPRESSIONS.excited, squint: 0.35 }
    Object.assign(pose, face)
  }

  if (drive.expression === 'sleepy' && drive.mood == null) {
    // Asleep, the bite slowly heals into a plain bean and opens again, like a long breath.
    const k = still ? 0.5 : (1 - Math.cos((t * Math.PI * 2) / 7)) / 2
    Object.assign(pose, { bite: NOTCH * (1 - k) - 0.65 * k, bean: k, droop: 38, blink: 0, squash: 1 + Math.sin(t * 1.4) * 0.015 * wobble })
  }

  if (drive.spin) pose.curlRot = still ? -90 : -90 + t * 240

  if (drive.celebrate) {
    const ph = (t % 1.2) / 1.2
    Object.assign(pose, EXPRESSIONS.excited, {
      squint: 0.35, py: -0.3, ly: -0.15, blink: 0,
      bite: NOTCH * 1.35 + 0.08,
      hop: still ? 0 : -Math.abs(Math.sin(t * 5)) * 12,
      curlRot: still ? 40 : 40 + (ph < 0.5 ? (1 - (1 - ph / 0.5) ** 3) * 360 : 360),
      droop: 0,
    })
  }

  if (drive.face) Object.assign(pose, drive.face)
  return pose
}

/**
 * Builds the creature into `svg` and animates it from `read()` until the returned
 * cleanup runs. `still` draws one settled frame and never animates (avatars, reduced motion).
 */
export function mountCreature(svg: SVGSVGElement, read: () => Drive & { paused: boolean }, paint: Paint, still: boolean) {
  const reduce = still || window.matchMedia('(prefers-reduced-motion: reduce)').matches
  const creature = build(svg, paint)
  const start = performance.now()
  let pose: Pose | null = null
  let frame = 0
  let visible = true
  let lastProgress = read().progress ?? 0
  let cheerUntil = -1

  const step = (now: number) => {
    const drive = read()
    const t = (now - start) / 1000
    if (!drive.paused || !pose) {
      const progress = drive.progress ?? 0
      if (drive.breathe && lastProgress > 0.9 && progress < 0.1) cheerUntil = t + 0.9
      lastProgress = progress
      const goal = target(drive, t, reduce, t < cheerUntil)
      if (!pose || reduce) pose = goal
      else {
        for (const key of Object.keys(goal) as (keyof Pose)[]) {
          // Angles go the short way round, so a spin never rewinds.
          const diff = key === 'curlRot' ? (((goal[key] - pose[key]) % 360) + 540) % 360 - 180 : goal[key] - pose[key]
          pose[key] += diff * 0.16
        }
      }
      creature.draw(pose, t, reduce)
    }
    if (!reduce && visible) frame = requestAnimationFrame(step)
  }

  // Only animate while on screen; a page full of avatars costs nothing.
  const observer = reduce ? null : new IntersectionObserver(([entry]) => {
    const was = visible
    visible = entry.isIntersecting
    if (visible && !was) frame = requestAnimationFrame(step)
  })
  observer?.observe(svg)
  step(performance.now())

  return {
    redraw: () => { if (reduce) step(performance.now()) },
    destroy: () => {
      cancelAnimationFrame(frame)
      observer?.disconnect()
      creature.root.remove()
    },
  }
}
