import { useEffect, useState } from 'react'
import type { Account, ClubEntry } from '../../apis/accounts/objects/account'
import { GetStandingsApi } from '../../apis/football/GetStandingsApi'
import type { CareerSnapshot, Standing } from '../../apis/football/objects/career'
import type { Lineup } from '../../apis/football/objects/match'
import { MatchCentre } from './components/MatchCentre'
import { Navigation, pageTitles } from './components/Navigation'
import { Overview } from './components/Overview'
import { Room } from './components/Room'
import { Squad } from './components/Squad'
import { Tactics } from './components/Tactics'
import { Training } from './components/Training'
import { advanceCalendar } from './functions/calendar'
import { clubGames, currentTactic, dateTime, defaultLineup, live, managedTeam, played, squadOf, teamName } from './functions/football'
import { defaultTactic } from './functions/seed'
import { useCareer } from './hooks/useCareer'
import type { DeskPage, Run } from './objects/desk'

export function CoachDesk({ account, club, catalog, signOut }: {
  account: Account; club: ClubEntry; catalog: ClubEntry[]; signOut: () => void
}) {
  const { load, busy, notice, run, worldId, retry, dismiss } = useCareer(account, club, catalog)
  if (load.status !== 'ready') return <main className="grid min-h-dvh place-items-center px-5">
    <section className="panel w-full max-w-md p-6 sm:p-8" aria-live="polite">
      <span className="grid size-11 place-items-center rounded-xl bg-accent text-xl font-black text-ink">边</span>
      <h1 className="mt-5 text-2xl font-bold">{load.status === 'loading' ? '正在载入执教存档' : '暂时无法打开存档'}</h1>
      <p className="mt-3 text-sm leading-relaxed text-muted">
        {load.status === 'loading' ? '正在读取球队、赛程和战术。' : load.message}
      </p>
      {load.status === 'error' && <button type="button" className="primary mt-5" onClick={retry}>重试连接</button>}
      <button type="button" className="secondary mt-5 ml-2" onClick={signOut}>退出登录</button>
    </section>
  </main>
  return <Desk snapshot={load.snapshot} worldId={worldId} busy={busy} run={run} notice={notice} dismiss={dismiss} signOut={signOut} />
}

function Desk({ snapshot, worldId, busy, run, notice, dismiss, signOut }: {
  snapshot: CareerSnapshot; worldId: string; busy: boolean; run: Run
  notice: { tone: 'success' | 'error'; message: string } | null; dismiss: () => void; signOut: () => void
}) {
  const [page, setPage] = useState<DeskPage>('overview')
  const [draft, setDraft] = useState<{ key: string; lineup: Lineup } | null>(null)
  const [table, setTable] = useState<{ key: string; rows: Standing[] | null } | null>(null)
  const { state } = snapshot
  const team = managedTeam(state)
  const club = teamName(state, team)
  const roster = squadOf(state, team)
  const games = clubGames(state, team)
  const fixture = games.find(live) ?? games.find(match => !played(match))
  const tactic = currentTactic(state)
  const season = state.seasons.find(entry => entry.id === fixture?.seasonId) ?? state.seasons.at(-1)
  const standingsKey = season ? season.id + ':' + snapshot.revision : ''
  const draftKey = team + ':' + (fixture?.id ?? '') + ':' + roster.map(player => player.id).join(',')
  const lineup = tactic ? (draft?.key === draftKey ? draft.lineup : defaultLineup(tactic, roster, state.at)) : undefined

  useEffect(() => {
    if (!season) return
    let current = true
    void new GetStandingsApi({ worldId, seasonId: season.id, revision: snapshot.revision }).send().then(
      rows => { if (current) setTable({ key: standingsKey, rows }) },
      () => { if (current) setTable({ key: standingsKey, rows: null }) },
    )
    return () => { current = false }
  }, [worldId, season?.id, standingsKey, snapshot.revision])

  function navigate(section: DeskPage) {
    setPage(section)
    window.scrollTo({ top: 0, behavior: 'instant' })
  }

  async function advance() {
    if (!fixture) return
    if (live(fixture) || fixture.kickoff <= state.at) { navigate('match'); return }
    const ok = await run(send => advanceCalendar(state, team, fixture.kickoff, send), '已推进至开球时间。')
    if (ok) navigate('match')
  }

  return <div className="mx-auto grid min-h-dvh max-w-[1920px] md:grid-cols-[218px_minmax(0,1fr)]">
    <Navigation club={club} teamId={team} page={page} onNavigate={navigate} />
    <main className="min-w-0">
      <header className="flex flex-wrap items-center justify-between gap-3 border-b border-line bg-sidebar px-5 py-3.5 sm:px-8">
        <div className="flex flex-wrap items-center gap-x-2.5 gap-y-1 text-sm text-muted">
          <span>{club}</span><span aria-hidden className="text-slate-600">/</span><span className="font-semibold text-white">{pageTitles[page]}</span>
        </div>
        <div className="flex flex-wrap items-center gap-2">
          <time dateTime={state.at} className="rounded-lg border border-line bg-inset px-3 py-1.5 text-sm font-medium tabular-nums text-slate-200">
            {dateTime(state.at)}
          </time>
          <button type="button" className="secondary" disabled={busy} onClick={signOut}>退出登录</button>
        </div>
      </header>
      <div className="mx-auto max-w-[1480px] px-5 pt-6 pb-10 sm:px-8">
        <div className="mb-5 flex min-h-15 flex-wrap items-end justify-between gap-3">
          <div><p className="eyebrow">{season?.name ?? club}</p>
            <h1 className="mt-1.5 text-3xl font-black tracking-tight sm:text-[34px]">{pageTitles[page]}</h1></div>
          {busy && <span role="status" className="rounded-full border border-line bg-panel px-3 py-1.5 text-sm text-accent">正在同步…</span>}
        </div>
        {notice && <div role={notice.tone === 'error' ? 'alert' : 'status'}
          className={`mb-4 flex items-center justify-between gap-3 rounded-lg border px-4 py-2.5 text-sm ${notice.tone === 'error' ? 'border-[#55343b] bg-[#2c1d28] text-rose-action' : 'border-[#425738] bg-accent-soft text-accent'}`}>
          <span>{notice.message}</span><button className="rounded px-1.5" type="button" aria-label="关闭提示" onClick={dismiss}>×</button>
        </div>}
        {page === 'overview' && <Overview state={state} team={team} fixture={fixture} tactic={tactic} lineup={lineup} roster={roster}
          standings={table?.key === standingsKey ? table.rows : null} standingsError={!season || (table?.key === standingsKey && table.rows === null)}
          navigate={navigate} onContinue={() => void advance()} busy={busy} />}
        {page === 'match' && <MatchCentre worldId={worldId} state={state} team={team} primary={fixture} tactic={tactic} lineup={lineup}
          busy={busy} run={run} onAdvance={() => void advance()} onEditRoster={() => navigate('squad')} />}
        {page === 'squad' && <Squad state={state} roster={roster} tactic={tactic} lineup={lineup}
          change={value => setDraft({ key: draftKey, lineup: value })} />}
        {page === 'tactics' && <Tactics key={tactic ? tactic.id + ':' + tactic.version : 'new'} tactic={tactic ?? defaultTactic}
          lineup={lineup} roster={roster} fixture={fixture} teamId={team} busy={busy} run={run} isNew={!tactic} />}
        {page === 'training' && <Training state={state} team={team} roster={roster} tactic={tactic} run={run} busy={busy} />}
        {page === 'room' && <Room state={state} team={team} roster={roster} run={run} busy={busy}
          worldId={worldId} revision={snapshot.revision} />}
      </div>
    </main>
  </div>
}
