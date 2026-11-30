import { useRef, type ReactElement } from 'react'
import { Navigate, Route, Routes } from 'react-router-dom'
import { useAppStore } from './store/AppStore'
import { CalojoyLogo } from './components/CalojoyLogo'
import { LoginPage, RegisterPage } from './pages/AuthPages'
import { InitialPlanPage } from './pages/InitialPlanPage'
import { HomePage } from './pages/HomePage'
import { CapturePage, FoodEntryPage, EditMealPage, FoodLogPage, FoodReviewPage, MealLoggedPage, PointsEarnedPage } from './pages/FoodPages'
import { ActivityDetailsPage, ActivityDonePage, ActivityLogPage, ActivityPostTimerPage, ActivityReviewPage, LogAfterwardsPage, TimerPage } from './pages/ActivityPages'
import { XpPage, FriendsPage, NotificationsPage, RankingPage } from './pages/ProgressPages'
import { EditProfilePage, ProfilePage } from './pages/ProfilePage'
import { AdminPage } from './pages/AdminPage'
import { AppShell } from './components/AppShell'
import { Button } from './components/UI'

/** Shown while `GET /user` decides whether the session cookie is still good. */
function SessionSplash() {
  return (
    <div className="phone-shell session-splash">
      <CalojoyLogo animate loop size="lg" wordmark />
      <p>Checking your session…</p>
    </div>
  )
}

/** Signed in — profile optional, so onboarding itself can render. */
function RequireAuth({ children }: { children: ReactElement }) {
  const { state } = useAppStore()
  if (state.status === 'loading') return <SessionSplash />
  if (!state.authenticated) return <Navigate to="/login" replace />
  if (state.user?.admin) return <Navigate to="/admin" replace />
  return children
}

/** Signed in *and* onboarded: everything that reads the nutrition target. */
function RequireProfile({ children }: { children: ReactElement }) {
  const { state } = useAppStore()
  if (state.status === 'loading') return <SessionSplash />
  if (!state.authenticated) return <Navigate to="/login" replace />
  // The admin account has no profile; its home is the admin panel.
  if (state.user?.admin) return <Navigate to="/admin" replace />
  if (!state.onboarded) return <Navigate to="/plan" replace />
  return children
}

/**
 * Keeps signed-in users off the login/register screens. Once the form has been
 * shown signed out, a sign-in from that form is left to the page, which
 * navigates itself (the login screen first plays its success animation).
 */
function PublicOnly({ children }: { children: ReactElement }) {
  const { state } = useAppStore()
  const shownSignedOut = useRef(false)
  if (state.status === 'loading') return <SessionSplash />
  if (!state.authenticated) shownSignedOut.current = true
  if (state.authenticated && !shownSignedOut.current) return <Navigate to={state.onboarded ? '/home' : '/plan'} replace />
  return children
}

/** /admin: the normal login screen, then the admin panel for the admin account. */
function AdminRoute() {
  const { state, signOut } = useAppStore()
  if (state.status === 'loading') return <SessionSplash />
  if (!state.authenticated) return <LoginPage admin />
  if (state.user?.admin) return <AdminPage />
  return (
    <AppShell>
      <p>{state.user?.email} is not an admin account.</p>
      <Button wide={false} onClick={() => void signOut()}>Sign out</Button>
    </AppShell>
  )
}

function StartRoute() {
  const { state } = useAppStore()
  if (state.status === 'loading') return <SessionSplash />
  if (!state.authenticated) return <Navigate to="/login" replace />
  return <Navigate to={state.onboarded ? '/home' : '/plan'} replace />
}

const protectedRoutes: { path: string; element: ReactElement }[] = [
  { path: '/home', element: <HomePage /> },
  { path: '/food', element: <FoodEntryPage /> },
  { path: '/food/history', element: <FoodLogPage /> },
  { path: '/food/new', element: <FoodEntryPage /> },
  { path: '/activity', element: <ActivityDetailsPage /> },
  { path: '/activity/history', element: <ActivityLogPage /> },
  { path: '/activity/new', element: <ActivityDetailsPage /> },
  { path: '/ranking', element: <RankingPage /> },
  { path: '/notifications', element: <NotificationsPage /> },
  { path: '/profile/friends', element: <FriendsPage /> },
  { path: '/xp', element: <XpPage /> },
  { path: '/profile/edit', element: <EditProfilePage /> },
  { path: '/food/capture', element: <CapturePage /> },
  { path: '/food/review', element: <FoodReviewPage /> },
  { path: '/food/edit', element: <EditMealPage /> },
  { path: '/food/logged', element: <MealLoggedPage /> },
  { path: '/food/points', element: <PointsEarnedPage /> },
  { path: '/activity/timer', element: <TimerPage /> },
  // The timer's Stop button hands off here — this used to be aliased to
  // ActivityDetailsPage (the log form), which is why Stop looked like it
  // just bounced back to "Activity".
  { path: '/activity/details', element: <ActivityPostTimerPage /> },
  { path: '/activity/review', element: <ActivityReviewPage /> },
  { path: '/activity/done', element: <ActivityDonePage /> },
  { path: '/activity/afterwards', element: <LogAfterwardsPage /> },
  { path: '/profile', element: <ProfilePage /> },
]

export default function App() {
  return (
    <Routes>
      <Route path="/" element={<StartRoute />} />
      <Route path="/login" element={<PublicOnly><LoginPage /></PublicOnly>} />
      <Route path="/register" element={<PublicOnly><RegisterPage /></PublicOnly>} />
      <Route path="/admin" element={<AdminRoute />} />
      <Route path="/admin5619" element={<Navigate to="/admin" replace />} />
      <Route path="/plan" element={<RequireAuth><InitialPlanPage /></RequireAuth>} />
      {protectedRoutes.map(({ path, element }) => (
        <Route key={path} path={path} element={<RequireProfile>{element}</RequireProfile>} />
      ))}
      <Route path="*" element={<Navigate to="/" replace />} />
    </Routes>
  )
}
