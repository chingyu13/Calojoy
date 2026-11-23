/**
 * Dev-only creature kit at /creatures.html (`npm run frontend`): every expression,
 * every behaviour and where each one is used in the app, so the creature can be
 * reviewed without signing in or faking data. Not part of the production build —
 * Vite only bundles index.html.
 */
import { StrictMode, useEffect, useState, type ReactNode } from 'react'
import { createRoot } from 'react-dom/client'
import { Creature, EXPRESSIONS, TONES, type Expression, type Tone } from '../components/Creature'
import { CreatureRing } from '../components/CreatureRing'
import '../styles.css'

/** Where each expression appears, and what triggers it. */
const USES: Record<Expression, { name: string; where: string }> = {
  calm: { name: 'Calm', where: 'Default. Login, Register, Home behind the suggestions.' },
  curious: { name: 'Curious', where: 'Food entry and photo, Food review, About you, Activity details.' },
  surprised: { name: 'Surprised', where: 'Food review when one meal is over 40% of the daily target.' },
  focused: { name: 'Focused', where: 'Timer, counting up or focusing in a countdown.' },
  excited: { name: 'Excited', where: 'Meal logged, Activity logged, Points earned; Home at 100%.' },
  proud: { name: 'Proud', where: 'Level ring on Progress, Activity review before confirming.' },
  tired: { name: 'Tired', where: 'Countdown timer, resting between rounds (melts).' },
  anxious: { name: 'Anxious', where: 'Streak at risk: sweat runs down the bite.' },
  sad: { name: 'Sad', where: 'Streak ended; Home when over 115% of the calorie target.' },
  sleepy: { name: 'Sleepy', where: 'Login before the logo is drawn; Home from 23:00 to 05:00.' },
}

const SCREENS: { screen: string; use: string; code: string }[] = [
  { screen: 'Login', use: 'Peeks from the bottom edge. Wakes when the logo is drawn, watches the fields, shuts its eyes on the password, spins its curl while signing in, hops on success.', code: '<Creature expression watch face={{ open }} spin celebrate />' },
  { screen: 'Register, About you', use: 'Watches the field you are filling in.', code: '<Mascot expression="calm|curious" watch />' },
  { screen: 'Home', use: 'Hides behind the suggestion cards with only its eyes over the edge. Its face follows today’s goal (mood 0 → 1), the time of day and the calorie target.', code: '<Mascot mood={goalPct / 100} watch className="fj-peek" />' },
  { screen: 'Food entry, Capture', use: 'Inside the photo frame, curious about what you type or shoot.', code: '<Mascot expression="curious" watch />' },
  { screen: 'Food review', use: 'Icon beside “Here’s what I spotted”: curious, or surprised by a big meal.', code: '<Mascot expression={big ? "surprised" : "curious"} />' },
  { screen: 'Timer', use: 'Sits in the ring and watches the dot. Breathes, puffs, widens its eyes near the end of the minute and cheers when it wraps. Melts while resting; dims when paused.', code: '<CreatureRing fraction expression="focused|tired" breathe paused />' },
  { screen: 'Logged (food, activity)', use: 'Hops and flicks its curl round.', code: '<Mascot expression="excited" celebrate />' },
  { screen: 'Progress', use: 'Proud in the XP ring; celebrates the first time a new level is seen.', code: '<CreatureRing expression="proud" celebrate={newLevel} label />' },
  { screen: 'Streak ended', use: 'Sad; still after the first visit.', code: '<Creature expression="sad" still={!fresh} />' },
  { screen: 'Avatars', use: 'A friendly face and colour per person, drawn once, never animated.', code: '<CreatureAvatar seed />' },
]

const card = { background: '#fff', borderRadius: 22, padding: 16 } as const

function Section({ title, note, children }: { title: string; note?: string; children: ReactNode }) {
  return (
    <section style={{ display: 'grid', gap: 12 }}>
      <div>
        <h2 style={{ margin: 0, fontSize: 22 }}>{title}</h2>
        {note && <p style={{ margin: '4px 0 0', color: '#85775a', maxWidth: 680 }}>{note}</p>}
      </div>
      {children}
    </section>
  )
}

function Kit() {
  const [seconds, setSeconds] = useState(0)
  const [mood, setMood] = useState(0)
  const [celebrate, setCelebrate] = useState(false)
  useEffect(() => {
    const timer = window.setInterval(() => setSeconds(s => s + 1), 1000)
    return () => window.clearInterval(timer)
  }, [])

  return (
    <main style={{ padding: 24, fontFamily: 'Nunito, system-ui', background: '#faf6ee', minHeight: '100vh', color: '#20170f', display: 'grid', gap: 32 }}>
      <header>
        <h1 style={{ margin: 0 }}>Calojoy creature kit</h1>
        <p style={{ margin: '6px 0 0', color: '#85775a', maxWidth: 680 }}>
          The logo’s C drawn thick enough to be a body, with a curved bite on the right and a C curl on top.
          Import <code>Creature</code>, <code>Mascot</code>, <code>CreatureRing</code> or <code>CreatureAvatar</code> from <code>src/components</code>.
        </p>
      </header>

      <Section title="Expressions" note="Pass one as `expression`. Each card says where the app uses it.">
        <div style={{ display: 'grid', gridTemplateColumns: 'repeat(auto-fill, minmax(170px, 1fr))', gap: 12 }}>
          {(Object.keys(EXPRESSIONS) as Expression[]).map(key => (
            <figure key={key} style={{ ...card, margin: 0, display: 'grid', justifyItems: 'center', gap: 6, textAlign: 'center' }}>
              <Creature expression={key} size={120} watch />
              <figcaption>
                <strong style={{ display: 'block' }}>{USES[key].name} <code style={{ color: '#85775a', fontWeight: 500 }}>{key}</code></strong>
                <span style={{ fontSize: 13, color: '#85775a' }}>{USES[key].where}</span>
              </figcaption>
            </figure>
          ))}
        </div>
      </Section>

      <Section title="Behaviours" note="Props that make it react to the UI. Try the controls: the watching creature follows them.">
        <div style={{ display: 'grid', gridTemplateColumns: 'repeat(auto-fill, minmax(240px, 1fr))', gap: 12 }}>
          <div style={{ ...card, display: 'grid', gap: 10, justifyItems: 'center' }}>
            <Creature expression="curious" size={120} watch />
            <strong>watch</strong>
            <input aria-label="Try typing" placeholder="Type here" style={{ width: '100%', padding: 10, borderRadius: 999, border: '1.5px solid #ece4d3' }} />
            <button type="button" className="button secondary">Or point at me</button>
          </div>
          <div style={{ ...card, display: 'grid', gap: 10, justifyItems: 'center' }}>
            <CreatureRing fraction={(seconds % 60) / 60} size={180} expression="focused" breathe />
            <strong>CreatureRing + breathe</strong>
            <span style={{ fontSize: 13, color: '#85775a' }}>{seconds % 60}s of this minute</span>
          </div>
          <div style={{ ...card, display: 'grid', gap: 10, justifyItems: 'center' }}>
            <Creature expression="calm" size={120} celebrate={celebrate} />
            <strong>celebrate</strong>
            <button type="button" className="button primary" onClick={() => { setCelebrate(true); window.setTimeout(() => setCelebrate(false), 2400) }}>Log it</button>
          </div>
          <div style={{ ...card, display: 'grid', gap: 10, justifyItems: 'center' }}>
            <Creature expression="calm" size={120} spin curl={0.65} />
            <strong>spin + curl</strong>
            <span style={{ fontSize: 13, color: '#85775a' }}>Something is in progress</span>
          </div>
          <div style={{ ...card, display: 'grid', gap: 10, justifyItems: 'center' }}>
            <Creature mood={mood} size={120} />
            <strong>mood {mood.toFixed(2)}</strong>
            <input aria-label="Mood" type="range" min={-100} max={100} value={mood * 100} onChange={e => setMood(Number(e.target.value) / 100)} style={{ width: '100%', accentColor: '#ffc83d' }} />
          </div>
          <div style={{ ...card, display: 'grid', gap: 10, justifyItems: 'center' }}>
            <Creature expression="focused" size={120} paused />
            <strong>paused</strong>
            <span style={{ fontSize: 13, color: '#85775a' }}>Frozen and dimmed</span>
          </div>
        </div>
      </Section>

      <Section title="Tones and sizes" note="Yellow is the creature. Other tones are only for other people’s avatars (`still`).">
        <div style={{ ...card, display: 'flex', flexWrap: 'wrap', alignItems: 'flex-end', gap: 18 }}>
          {(Object.keys(TONES) as Tone[]).map(t => <Creature key={t} expression="calm" tone={t} size={72} still label={t} />)}
          <span style={{ width: 1, alignSelf: 'stretch', background: '#ece4d3' }} />
          {[96, 56, 32].map(s => <Creature key={s} expression="calm" size={s} />)}
        </div>
      </Section>

      <Section title="Where it lives" note="Each screen and the props it uses.">
        <div style={{ ...card, overflowX: 'auto' }}>
          <table style={{ width: '100%', borderCollapse: 'collapse', fontSize: 14 }}>
            <thead><tr>{['Screen', 'What it does', 'Code'].map(h => <th key={h} style={{ textAlign: 'left', padding: 8, borderBottom: '1px solid #ece4d3' }}>{h}</th>)}</tr></thead>
            <tbody>
              {SCREENS.map(row => (
                <tr key={row.screen}>
                  <td style={{ padding: 8, verticalAlign: 'top', fontWeight: 800, whiteSpace: 'nowrap' }}>{row.screen}</td>
                  <td style={{ padding: 8, verticalAlign: 'top' }}>{row.use}</td>
                  <td style={{ padding: 8, verticalAlign: 'top' }}><code>{row.code}</code></td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      </Section>
    </main>
  )
}

createRoot(document.getElementById('root')!).render(<StrictMode><Kit /></StrictMode>)
