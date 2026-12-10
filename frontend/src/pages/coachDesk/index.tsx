import type { Account, ClubEntry } from '../../apis/accounts/objects/account'
import type { CareerSnapshot } from '../../apis/career/objects/career'
import { CareerLoadStatus } from './components/CareerLoadStatus'
import { DeskHeader, DeskHeading } from './components/DeskHeader'
import { DeskNotice } from './components/DeskNotice'
import { MatchCentre } from './components/MatchCentre'
import { Navigation, pageTitles } from './components/Navigation'
import { Overview } from './components/Overview'
import { Room } from './components/Room'
import { Squad } from './components/Squad'
import { Tactics } from './components/Tactics'
import { Training } from './components/Training'
import { defaultTactic } from './functions/seed'
import { useCareer } from './hooks/useCareer'
import { useDesk } from './hooks/useDesk'
import type { Notice, Run } from './objects/desk'

export function CoachDesk({ account, club, catalog, signOut }: {
  account: Account; club: ClubEntry; catalog: ClubEntry[]; signOut: () => void
}) {
  const { load, busy, notice, run, worldId, retry, dismiss } = useCareer(account, club, catalog)
  if (load.status !== 'ready') {
    return <CareerLoadStatus load={load} retry={retry} signOut={signOut} />
  }
  return <Desk snapshot={load.snapshot} worldId={worldId} busy={busy} run={run} notice={notice} dismiss={dismiss} signOut={signOut} />
}

function Desk({ snapshot, worldId, busy, run, notice, dismiss, signOut }: {
  snapshot: CareerSnapshot; worldId: string; busy: boolean; run: Run
  notice: Notice | null; dismiss: () => void; signOut: () => void
}) {
  const {
    state, page, team, club, roster, fixture, tactic, season, lineup, standings, standingsError,
    navigate, advance, changeLineup,
  } = useDesk(snapshot, worldId, run)
  const title = pageTitles[page]

  return <div className="mx-auto grid min-h-dvh max-w-[1920px] md:grid-cols-[218px_minmax(0,1fr)]">
    <Navigation club={club} teamId={team} page={page} onNavigate={navigate} />
    <main className="min-w-0">
      <DeskHeader club={club} title={title} at={state.at} busy={busy} signOut={signOut} />
      <div className="mx-auto max-w-[1480px] px-5 pt-6 pb-10 sm:px-8">
        <DeskHeading seasonName={season?.name ?? club} title={title} busy={busy} />
        {notice && <DeskNotice notice={notice} dismiss={dismiss} />}

        {page === 'overview' && <Overview state={state} team={team} fixture={fixture} tactic={tactic} lineup={lineup} roster={roster}
          standings={standings} standingsError={standingsError} navigate={navigate} onContinue={advance} busy={busy} />}
        {page === 'match' && <MatchCentre worldId={worldId} state={state} team={team} primary={fixture} tactic={tactic} lineup={lineup}
          busy={busy} run={run} onAdvance={advance} onEditRoster={() => navigate('squad')} />}
        {page === 'squad' && <Squad state={state} roster={roster} tactic={tactic} lineup={lineup} change={changeLineup} />}
        {page === 'tactics' && <Tactics key={tactic ? tactic.id + ':' + tactic.version : 'new'} tactic={tactic ?? defaultTactic}
          lineup={lineup} roster={roster} fixture={fixture} teamId={team} busy={busy} run={run} isNew={!tactic} />}
        {page === 'training' && <Training state={state} team={team} roster={roster} tactic={tactic} run={run} busy={busy} />}
        {page === 'room' && <Room state={state} team={team} roster={roster} run={run} busy={busy}
          worldId={worldId} revision={snapshot.revision} />}
      </div>
    </main>
  </div>
}
