import { useState } from 'react'
import { AdvanceMatchApi } from '../../../apis/football/AdvanceMatchApi'
import { ChangeMatchPlanApi } from '../../../apis/football/ChangeMatchPlanApi'
import { ResolveMatchSummaryApi } from '../../../apis/football/ResolveMatchSummaryApi'
import { StartMatchApi } from '../../../apis/football/StartMatchApi'
import type { CareerState } from '../../../apis/football/objects/career'
import type { Fixture, Lineup, MatchPlan, MatchSelection, Tactic } from '../../../apis/football/objects/match'
import { clubGames, currentTactic, dateTime, defaultLineup, detailsOf, eventLabel, formationMarkers, live, played, playerName, replayMarkers, scoreOf, squadOf, teamName } from '../functions/football'
import type { Run } from '../objects/desk'
import { Crest, Empty, PanelHeader, Pitch } from './Visuals'

export function MatchCentre({ state, team, primary, tactic, lineup, busy, run, onAdvance, onEditRoster }: {
  state: CareerState; team: string; primary?: Fixture; tactic?: Tactic; lineup?: Lineup; busy: boolean; run: Run
  onAdvance: () => void; onEditRoster: () => void
}) {
  const [chosen, setChosen] = useState(primary?.id ?? '')
  const fixtures = clubGames(state, team)
  const fixture = fixtures.find(match => match.id === chosen) ?? primary ?? fixtures.at(-1)
  if (!fixture) return <Empty>当前没有可查看的比赛。</Empty>

  return <div className="space-y-5">
    <section className="panel px-5 py-4">
      <label className="flex flex-wrap items-center gap-3 text-sm text-muted">
        <span>选择比赛</span>
        <select aria-label="选择比赛" className="field sm:max-w-sm" value={fixture.id} onChange={event => setChosen(event.target.value)}>
          {fixtures.map(match => <option key={match.id} value={match.id}>
            {dateTime(match.kickoff)} · {teamName(state, match.home)} 对 {teamName(state, match.away)}
          </option>)}
        </select>
      </label>
    </section>
    <FixtureBoard key={fixture.id} state={state} team={team} fixture={fixture} tactic={tactic}
      lineup={lineup} busy={busy} run={run} onAdvance={onAdvance} onEditRoster={onEditRoster}
      isNext={fixture.id === primary?.id} />
  </div>
}

function FixtureBoard({ state, team, fixture, tactic, lineup, busy, run, isNext, onAdvance, onEditRoster }: {
  state: CareerState; team: string; fixture: Fixture; tactic?: Tactic; lineup?: Lineup
  busy: boolean; run: Run; isNext: boolean; onAdvance: () => void; onEditRoster: () => void
}) {
  const [frameIndex, setFrameIndex] = useState<number | null>(null)
  const details = detailsOf(fixture)
  const score = scoreOf(fixture)
  const frames = details?.frames ?? []
  const index = Math.min(frameIndex ?? frames.length - 1, frames.length - 1)
  const frame = frames[index]
  const clubRoster = squadOf(state, team)
  const inPlay = live(fixture)
  const finished = played(fixture)
  const nextReady = isNext && !inPlay && !finished && state.at === fixture.kickoff
  const currentPlan = [...(details?.plans ?? [])].reverse().find(plan => plan.teamId === team)
  const matchRoster = details?.participants ?? state.athletes
  const canStart = nextReady && !!tactic && lineup?.starters.length === 11 &&
    !!currentTactic(state, true) && squadOf(state, fixture.home === team ? fixture.away : fixture.home).length >= 11

  async function start() {
    if (!tactic || !lineup || !canStart) return
    const opponent = fixture.home === team ? fixture.away : fixture.home
    const opponentTactic = currentTactic(state, true)!
    const player: MatchSelection = { tacticId: tactic.id, tacticVersion: tactic.version, lineup }
    const other: MatchSelection = {
      tacticId: opponentTactic.id, tacticVersion: opponentTactic.version,
      lineup: defaultLineup(opponentTactic, squadOf(state, opponent), state.at),
    }
    if (other.lineup.starters.length < 11) {
      await run(async () => { throw new Error('对手的可用球员不足 11 人。') }, '')
      return
    }
    await run(async send => {
      const simultaneous = state.matches.filter(match =>
        match.id !== fixture.id && match.kickoff === fixture.kickoff && 'Scheduled' in match.state)
      for (const match of simultaneous) {
        await send(write => new ResolveMatchSummaryApi({ write, matchId: match.id }))
      }
      await send(write => new StartMatchApi({
        write, matchId: fixture.id, home: fixture.home === team ? player : other, away: fixture.home === team ? other : player,
      }))
    }, '比赛已开球。')
    setFrameIndex(null)
  }

  const markers = frame && details ? replayMarkers(frame, details.plans, matchRoster)
    : currentPlan ? formationMarkers(currentPlan.tactic, currentPlan.lineup, matchRoster, 'inPossession')
    : tactic && lineup ? formationMarkers(tactic, lineup, clubRoster, 'inPossession') : []
  const events = details?.events ?? []
  return <div className="grid items-start gap-5 xl:grid-cols-[1.6fr_1fr]">
    <section className="panel min-w-0">
      <div className="grid grid-cols-[1fr_auto_1fr] items-center gap-4 rounded-t-2xl border-b border-line bg-inset px-5 py-5 text-center">
        {[fixture.home, fixture.away].map((side, slot) => <div key={side} className={slot ? 'col-start-3 row-start-1' : 'row-start-1'}>
          <Crest id={side} /><h2 className="mt-1 text-sm font-bold sm:text-base">{teamName(state, side)}</h2>
        </div>)}
        <div className="col-start-2 row-start-1">
          <div className="font-mono text-3xl font-bold text-accent">{score ? score.homeGoals + ' : ' + score.awayGoals : 'VS'}</div>
          <p className="mt-1 text-xs text-muted">{finished ? '已完赛' : inPlay ? details!.clock.minute + '′ 进行中' : dateTime(fixture.kickoff)}</p>
        </div>
      </div>
      <div className="p-5">
        <Pitch markers={markers} ball={frame?.ball} labels={!frame} />
        {frame ? <div className="mt-3 flex items-center gap-3 text-sm text-muted">
          <span className="w-12 font-mono text-accent">{frame.clock.minute}′</span>
          <input aria-label="比赛回放帧" className="min-w-0 flex-1 accent-accent" type="range" min={0} max={frames.length - 1} value={index}
            onChange={event => setFrameIndex(Number(event.target.value))} />
          <button className="secondary" type="button" onClick={() => setFrameIndex(null)} disabled={index === frames.length - 1}>最新帧</button>
        </div> : <p className="mt-3 text-sm text-muted">
          {finished ? '该场只结算了赛果。' : inPlay ? '推进比赛后可查看关键帧。' : '赛前站位 · 有球'}
        </p>}
        {!finished && <div className="mt-5 flex flex-wrap items-center gap-2">
          {inPlay ? <button className="primary" disabled={busy} onClick={() => void run(
            send => send(write => new AdvanceMatchApi({ write, matchId: fixture.id })), '已推进比赛。').then(ok => { if (ok) setFrameIndex(null) })}>推进比赛</button>
            : nextReady ? <button className="primary" disabled={busy || !canStart} onClick={() => void start()}>开球</button>
            : isNext && <button className="primary" disabled={busy || fixture.kickoff <= state.at} onClick={onAdvance}>推进至比赛日</button>}
          {!inPlay && <button className="secondary" onClick={onEditRoster}>查看首发</button>}
          {nextReady && !canStart && <span className="text-sm text-muted">两队各需 11 名可用首发。</span>}
        </div>}
      </div>
    </section>
    <div className="space-y-5">
      {inPlay && currentPlan && <Substitutions state={state} fixture={fixture} plan={currentPlan} roster={matchRoster} busy={busy} run={run} />}
      <section className="panel">
        <PanelHeader title="关键事件" description={events.length ? events.length + ' 条比赛记录' : undefined} />
        <div className="max-h-[470px] overflow-y-auto px-5 pb-5">
          {events.length ? [...events].reverse().map((event, eventIndex) => <button type="button"
            className="flex w-full items-start gap-3 border-t border-line py-3 text-left text-sm hover:text-accent"
            key={eventIndex}
            onClick={() => {
              const after = frames.findIndex(value => value.clock.minute > event.clock.minute ||
                (value.clock.minute === event.clock.minute && value.clock.sequence > event.clock.sequence))
              if (frames.length) setFrameIndex(after < 0 ? frames.length - 1 : Math.max(0, after - 1))
            }}>
            <span className="w-8 shrink-0 font-mono text-accent">{event.clock.minute}′</span>
            <span className={'Goal' in event.action ? 'font-bold text-accent' : 'text-slate-200'}>{eventLabel(event.action, matchRoster, state)}</span>
          </button>) : <Empty>球场事件会在比赛推进后显示。</Empty>}
        </div>
      </section>
    </div>
  </div>
}

function Substitutions({ state, fixture, plan, roster, busy, run }: {
  state: CareerState; fixture: Fixture; plan: MatchPlan; roster: ReturnType<typeof squadOf>; busy: boolean; run: Run
}) {
  const [outgoing, setOutgoing] = useState('')
  const [incoming, setIncoming] = useState('')
  const details = detailsOf(fixture)!
  const used = fixture.home === plan.teamId ? details.substitutionsHome : details.substitutionsAway
  const viable = plan.lineup.substitutes.filter(id => !details.appearances.includes(id))
  const off = plan.lineup.starters.some(entry => entry.athleteId === outgoing) ? outgoing : ''
  const on = viable.includes(incoming) ? incoming : ''
  async function apply() {
    if (!off || !on) return
    const lineup = {
      starters: plan.lineup.starters.map(entry => entry.athleteId === off ? { ...entry, athleteId: on } : entry),
      substitutes: plan.lineup.substitutes.filter(id => id !== on),
    }
    const success = await run(send => send(write => new ChangeMatchPlanApi({
      write, matchId: fixture.id, teamId: plan.teamId,
      selection: { tacticId: plan.tactic.id, tacticVersion: plan.tactic.version, lineup },
    })), '换人已生效。')
    if (success) { setOutgoing(''); setIncoming('') }
  }
  return <section className="panel">
    <PanelHeader title="临场换人" description={teamName(state, plan.teamId) + ' · 已用 ' + used + ' / 5'} />
    <div className="grid grid-cols-2 gap-3 px-5 pb-5">
      <label className="space-y-1 text-sm text-muted"><span>换下</span><select className="field" value={off} onChange={event => setOutgoing(event.target.value)}>
        <option value="">选择首发</option>{plan.lineup.starters.map(entry => <option value={entry.athleteId} key={entry.athleteId}>{playerName(roster, entry.athleteId)}</option>)}</select></label>
      <label className="space-y-1 text-sm text-muted"><span>换上</span><select className="field" value={on} onChange={event => setIncoming(event.target.value)}>
        <option value="">选择替补</option>{viable.map(id => <option value={id} key={id}>{playerName(roster, id)}</option>)}</select></label>
      <button className="secondary col-span-2" disabled={busy || !off || !on || used >= 5} onClick={() => void apply()}>确认换人</button>
    </div>
  </section>
}
