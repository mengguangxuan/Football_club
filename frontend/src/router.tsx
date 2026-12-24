import { useEffect, useState } from 'react'
import { useSession } from '@/system/session/useSession'
import { routeOf } from './navigation'
import { CareerLayout } from './layouts/CareerLayout'
import { Login } from './pages/login'
import { Register } from './pages/register'
import { ClubSelection } from './pages/clubSelection'
import { leagueNames } from './pages/clubSelection/labels'
import { OnboardingHeader } from './ui/auth/OnboardingHeader'
import { OnboardingStatus } from './ui/auth/OnboardingStatus'
import { CoachDesk } from './pages/coachDesk'
import { Squad } from './pages/squad'
import { Transfers } from './pages/transfers'
import { Tactics } from './pages/tactics'
import { Training } from './pages/training'
import { Room } from './pages/dressingRoom'
import { MatchCentre } from './pages/matchCentre'
import { MatchAnalysis } from './pages/matchAnalysis'

export function Router() {
  const [route, setRoute] = useState(() => routeOf(location.hash))
  const { phase, error, busy, authenticate, signOut, chooseClub, retryCatalog, showClubPicker } = useSession()
  useEffect(() => {
    const changed = () => {
      setRoute(routeOf(location.hash))
      window.scrollTo(0, 0)
    }
    window.addEventListener('hashchange', changed)
    return () => window.removeEventListener('hashchange', changed)
  }, [])
  useEffect(() => {
    if (phase.stage === 'career' && ['', '/login', '/register', '/clubs'].includes(route.path))
      location.replace('#/desk')
    if (phase.stage === 'clubs' && route.path !== '/clubs') location.replace('#/clubs')
    if (phase.stage === 'credentials' && !route.path) location.replace('#/login')
  }, [phase.stage, route.path])

  if (phase.stage === 'career') {
    const { club, account } = phase
    return (
      <CareerLayout
        key={account.id + ':' + club.id}
        page={route.page}
        analysis={route.analysis}
        worldId={account.id}
        club={club}
        league={leagueNames[club.league]}
        chooseClub={() => {
          showClubPicker()
          location.hash = '/clubs'
        }}
        signOut={signOut}
      >
        {error && <p role="alert">{error}</p>}
        {route.page === 'overview' && <CoachDesk />}
        {route.page === 'squad' && <Squad />}
        {route.page === 'transfers' && <Transfers />}
        {route.page === 'tactics' && <Tactics />}
        {route.page === 'training' && <Training />}
        {route.page === 'room' && <Room />}
        {route.page === 'match' &&
          (route.analysis && route.id ? (
            <MatchAnalysis key={route.id} id={route.id} params={route.params} />
          ) : (
            <MatchCentre id={route.id} />
          ))}
      </CareerLayout>
    )
  }
  return (
    <main className="mx-auto min-h-dvh max-w-6xl px-5 py-8 sm:px-10">
      <OnboardingHeader signedIn={'account' in phase} busy={busy} signOut={signOut} />
      {error && (
        <p role="alert" className="mb-5 text-rose-action">
          {error}
        </p>
      )}
      {(phase.stage === 'loading' || phase.stage === 'catalog') && (
        <OnboardingStatus stage={phase.stage} failed={!!error} retryCatalog={retryCatalog} />
      )}
      {phase.stage === 'credentials' &&
        (route.path === '/register' ? (
          <Register busy={busy} authenticate={authenticate} />
        ) : (
          <Login busy={busy} authenticate={authenticate} />
        ))}
      {phase.stage === 'clubs' && <ClubSelection clubs={phase.clubs} busy={busy} choose={chooseClub} />}
    </main>
  )
}
