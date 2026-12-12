import { leagueNames } from '../../apis/accounts/objects/account'
import { CoachDesk } from '../coachDesk'
import { ClubPicker } from './components/ClubPicker'
import { Credentials } from './components/Credentials'
import { OnboardingHeader } from './components/OnboardingHeader'
import { OnboardingStatus } from './components/OnboardingStatus'
import { useOnboarding } from './hooks/useOnboarding'

export function Onboarding() {
  const { phase, busy, error, authenticate, signOut, chooseClub, retryCatalog, showClubPicker } = useOnboarding()

  if (phase.stage === 'career') {
    return <>
      {error && <div role="alert" className="bg-[#352730] px-4 py-2 text-center text-rose-action">{error}</div>}
      <CoachDesk key={phase.account.id} worldId={phase.account.id} league={leagueNames[phase.club.league]}
        chooseClub={showClubPicker} signOut={() => void signOut()} />
    </>
  }

  return <main className="mx-auto min-h-dvh max-w-6xl px-5 py-8 sm:px-10">
    <OnboardingHeader signedIn={'account' in phase} busy={busy} signOut={signOut} />
    {error && <p role="alert" className="mb-5 rounded-lg border border-rose-action/50 bg-[#352730] p-3 text-sm text-rose-action">{error}</p>}
    {(phase.stage === 'loading' || phase.stage === 'catalog') &&
      <OnboardingStatus stage={phase.stage} failed={Boolean(error)} retryCatalog={retryCatalog} />}
    {phase.stage === 'credentials' && <Credentials busy={busy} authenticate={authenticate} />}
    {phase.stage === 'clubs' && <ClubPicker clubs={phase.clubs} busy={busy} choose={chooseClub} />}
  </main>
}
