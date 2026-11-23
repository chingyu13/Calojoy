import { useEffect, useState, type ReactNode } from 'react'
import { Activity, Bell, CloudOff, House, Salad, Trophy, UserRound } from 'lucide-react'
import { Link, NavLink } from 'react-router-dom'
import { ChallengeOfferDialog, ChallengeResultDialog, useChallengeOffer, useChallengeResult, useNotifications } from './Community'
import { InfoDialog } from './ProgressUI'
import { rewardsBetween } from './avatarRewards'
import { XP_PER_LEVEL } from '../services/businessRules'
import { useAppStore } from '../store/AppStore'

type Tab = 'home' | 'food' | 'activity' | 'ranking' | 'notifications' | 'profile'

const tabs: { id: Tab; label: string; path: string; icon: typeof House }[] = [
  { id: 'home', label: 'Home', path: '/home', icon: House },
  { id: 'food', label: 'Food', path: '/food', icon: Salad },
  { id: 'activity', label: 'Activity', path: '/activity', icon: Activity },
  { id: 'ranking', label: 'Ranking', path: '/ranking', icon: Trophy },
  { id: 'notifications', label: 'Alerts', path: '/notifications', icon: Bell },
  { id: 'profile', label: 'Profile', path: '/profile', icon: UserRound },
]

export function StatusBar() { return null }

export function BottomNav({ active }: { active: Tab }) {
  const { badge } = useNotifications()
  return (
    <nav className="bottom-nav figma-nav" aria-label="Main navigation">
      {tabs.map(({ id, label, path, icon: Icon }) => (
        <NavLink
          key={id}
          to={path}
          className={active === id ? 'active' : ''}
          aria-current={active === id ? 'page' : undefined}
        >
          <span className="nav-dot" aria-hidden="true"><Icon size={14} strokeWidth={2.4} /></span>
          <span>{label}</span>
          {id === 'notifications' && active !== id && badge > 0 && <span className="notif-badge" aria-label={`${badge} new`}>{badge > 9 ? '9+' : badge}</span>}
        </NavLink>
      ))}
    </nav>
  )
}

// The level to celebrate from, once the backend level passes the last level seen on this device.
function useLevelUp() {
  const { state } = useAppStore()
  const key = `calojoy.seenLevel.${state.user?.id ?? 'local'}`
  const [from, setFrom] = useState<number | null>(null)
  useEffect(() => {
    if (!state.levelSynced) return
    const seen = localStorage.getItem(key)
    if (seen == null) localStorage.setItem(key, String(state.level))
    else if (state.level > Number(seen)) setFrom(Number(seen))
  }, [key, state.level, state.levelSynced])
  const dismiss = () => {
    localStorage.setItem(key, String(state.level))
    setFrom(null)
  }
  return { from, level: state.level, dismiss }
}

// One popup at a time: a finished challenge, then a level-up, then (on Home) a new challenge offer.
function Popups({ home }: { home: boolean }) {
  const { result, dismiss } = useChallengeResult()
  const levelUp = useLevelUp()
  const offer = useChallengeOffer()
  if (home && result) return <ChallengeResultDialog challenge={result} onClose={dismiss} />
  if (levelUp.from != null) {
    return (
      <InfoDialog
        title="Level Up!"
        onClose={levelUp.dismiss}
        closeLabel="Nice!"
        actions={<Link className="button" to="/ranking" state={{ celebrate: true }} onClick={levelUp.dismiss}>View Progress</Link>}
      >
        <strong>Level {levelUp.from} → Level {levelUp.level}</strong><br />
        You've reached {((levelUp.level - 1) * XP_PER_LEVEL).toLocaleString()} lifetime XP.
        {rewardsBetween(levelUp.from, levelUp.level).length > 0 && (
          <>
            <br /><br /><strong>New for your creature</strong>
            <ul className="level-rewards">
              {rewardsBetween(levelUp.from, levelUp.level).map(reward => <li key={reward.level}>{reward.text}</li>)}
            </ul>
            <Link to="/profile" onClick={levelUp.dismiss}>Change your profile picture</Link>
          </>
        )}
      </InfoDialog>
    )
  }
  if (home && offer.due) return <ChallengeOfferDialog onClose={offer.snooze} />
  return null
}

export function AppShell({ children, active, className = '' }: { children: ReactNode; active?: Tab; className?: string }) {
  const { state, refresh } = useAppStore()
  const tab = active
  return (
    <div className={`phone-shell ${tab ? 'app-layout' : ''} ${className}`}>
      {tab && (
        <>
          <a className="skip-link" href="#main-content">Skip to main content</a>
          <BottomNav active={tab} />
        </>
      )}
      <div className="workspace">
        {state.syncError && (
          <div className="sync-banner" role="status">
            <CloudOff size={16} />
            <span>{state.syncError}</span>
            <button type="button" onClick={() => void refresh()}>Retry connection</button>
          </div>
        )}
        <main id="main-content" className="page-content">{children}</main>
        {state.authenticated && <Popups home={active === 'home'} />}
      </div>
    </div>
  )
}
