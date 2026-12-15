import { useEffect, useState } from 'react'
import { AdvanceMatchApi } from '../../../apis/matches/AdvanceMatchApi'
import { ChangeMatchPlanApi } from '../../../apis/matches/ChangeMatchPlanApi'
import { ResolveMatchSummaryApi } from '../../../apis/matches/ResolveMatchSummaryApi'
import { StartMatchApi } from '../../../apis/matches/StartMatchApi'
import type { CareerState } from '../../../apis/career/objects/career'
import type { Fixture, Lineup, MatchPlan, MatchSelection, Tactic } from '../../../apis/matches/objects/match'
import { clubGames, compareMatchClocks, currentTactic, dateTime, defaultLineup, detailsOf, eventLabel, formationMarkers, live, matchClockLabel, played, playerName, replayMarkers, scoreOf, squadOf, teamName } from '../functions/football'
import type { Run } from '../objects/desk'
import { useMatchPlayback } from '../hooks/useMatchPlayback'
import { Crest } from '../../../components/ui/Crest'
import { MatchAnalysis } from './MatchAnalysis'
import { Empty, PanelHeader, Pitch } from './Visuals'

export function MatchCentre({ worldId, state, team, primary, tactic, lineup, busy, run, onAdvance, onEditRoster }: {
  worldId: string; state: CareerState; team: string; primary?: Fixture; tactic?: Tactic; lineup?: Lineup; busy: boolean; run: Run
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
    <FixtureBoard key={worldId + ':' + fixture.id} worldId={worldId} state={state} team={team} fixture={fixture} tactic={tactic}
      lineup={lineup} busy={busy} run={run} onAdvance={onAdvance} onEditRoster={onEditRoster}
      isNext={fixture.id === primary?.id} />
    {played(fixture) && <MatchAnalysis key={'analysis:' + worldId + ':' + fixture.id}
      worldId={worldId} fixture={fixture} state={state} teamId={team} />}
  </div>
}

const playbackFrameMs = 200

function FixtureBoard({ worldId, state, team, fixture, tactic, lineup, busy, run, isNext, onAdvance, onEditRoster }: {
  worldId: string; state: CareerState; team: string; fixture: Fixture; tactic?: Tactic; lineup?: Lineup
  busy: boolean; run: Run; isNext: boolean; onAdvance: () => void; onEditRoster: () => void
}) {
  const [frameIndex, setFrameIndex] = useState<number | null>(null)
  const [mode, setMode] = useState<'full' | 'key'>('key')
  const [playing, setPlaying] = useState(false)
  const details = detailsOf(fixture)
  const beforeHalfTime = (details?.clock.minute ?? 0) < 45
  const events = details?.events ?? []
  const [showContacts, setShowContacts] = useState(false)
  const visibleEvents = showContacts ? events : events.filter(({ fact }) => !('Touch' in fact || 'Pass' in fact))
  const playback = useMatchPlayback(worldId, fixture.id, details?.clock.minute ?? 0, mode === 'full')
  const fullReplay = mode === 'full' && playback.frames.length > 0
  const frames = fullReplay ? playback.frames : details?.frames ?? []
  const index = Math.min(frameIndex ?? frames.length - 1, frames.length - 1)
  const frame = frames[index]
  const score = fullReplay && frame ? { homeGoals: 0, awayGoals: 0 } : scoreOf(fixture)
  if (fullReplay && frame && score) {
    for (const event of events) {
      if (compareMatchClocks(event.clock, frame.clock) > 0) break
      if ('Goal' in event.fact) {
        if (event.fact.Goal.teamId === fixture.home) score.homeGoals++
        else score.awayGoals++
      }
    }
  }
  const clubRoster = squadOf(state, team)
  const inPlay = live(fixture)
  const finished = played(fixture)
  const nextReady = isNext && !inPlay && !finished && state.at === fixture.kickoff
  const currentPlan = [...(details?.plans ?? [])].reverse().find(plan => plan.teamId === team)
  const matchRoster = details?.participants ?? state.athletes
  const canStart = nextReady && !!tactic && lineup?.starters.length === 11 &&
    !!currentTactic(state, true) && squadOf(state, fixture.home === team ? fixture.away : fixture.home).length >= 11

  useEffect(() => {
    if (!playing || !fullReplay || index >= frames.length - 1) return
    const timer = window.setTimeout(() => {
      setFrameIndex(index + 1)
      if (index + 1 === frames.length - 1) setPlaying(false)
    }, playbackFrameMs)
    return () => window.clearTimeout(timer)
  }, [playing, fullReplay, index, frames.length])

  function selectMode(next: 'full' | 'key') {
    if (mode === next) return
    setMode(next)
    setPlaying(false)
    setFrameIndex(next === 'full' ? 0 : null)
  }

  function seek(next: number | null) {
    setPlaying(false)
    setFrameIndex(next)
  }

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
        <Pitch markers={markers} ball={frame?.ball.position} labels={!frame} animate={playing} />
        {!!details?.frames.length && <div role="group" aria-label="回放模式" className="mt-3 flex flex-wrap items-center gap-2">
          <button type="button" aria-pressed={mode === 'full'} className={mode === 'full' ? 'primary' : 'secondary'}
            onClick={() => selectMode('full')}>完整回放</button>
          <button type="button" aria-pressed={mode === 'key'} className={mode === 'key' ? 'primary' : 'secondary'}
            onClick={() => selectMode('key')}>关键帧</button>
        </div>}
        {mode === 'full' && playback.loading && <p className="mt-3 text-sm text-muted" role="status">正在加载比赛回放…</p>}
        {mode === 'full' && playback.error && <div className="mt-3 flex items-center gap-2 text-sm" role="alert">
          <span>回放加载失败。</span><button className="secondary" type="button" onClick={playback.retry}>重试</button>
        </div>}
        {mode === 'full' && !fullReplay && !playback.loading && !playback.error &&
          <p className="mt-3 text-sm text-muted">这场比赛只保存了关键帧。</p>}
        {fullReplay && playback.frames[0].clock.minute > 0 &&
          <p className="mt-3 text-sm text-muted">完整回放从 {matchClockLabel(playback.frames[0].clock)} 开始。</p>}
        {frame ? <div className="mt-3 flex flex-wrap items-center gap-3 text-sm text-muted">
          {fullReplay && <button type="button" className="secondary" onClick={() => {
            if (playing) setPlaying(false)
            else {
              if (index === frames.length - 1) setFrameIndex(0)
              setPlaying(true)
            }
          }} disabled={frames.length < 2}>{playing ? '暂停' : '播放'}</button>}
          <span className="w-12 font-mono text-accent">{matchClockLabel(frame.clock)}</span>
          <input aria-label="比赛回放进度" className="min-w-0 flex-1 accent-accent" type="range" min={0} max={frames.length - 1} value={index}
            onChange={event => seek(Number(event.target.value))} />
          <button className="secondary" type="button" onClick={() => seek(null)} disabled={index === frames.length - 1}>最新帧</button>
        </div> : <p className="mt-3 text-sm text-muted">
          {finished ? '该场只结算了赛果。' : inPlay ? '推进比赛后可查看关键帧。' : '赛前站位 · 有球'}
        </p>}
        {!finished && <div className="mt-5 flex flex-wrap items-center gap-2">
          {inPlay ? <button className="primary" disabled={busy} onClick={() => {
            if (mode === 'key') seek(null)
            void run(send => send(write => new AdvanceMatchApi({ write, matchId: fixture.id })), beforeHalfTime ? '已到中场，可以换人。' : '比赛结束。')
          }}>{beforeHalfTime ? '推进至中场' : '推进至终场'}</button>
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
        <PanelHeader title="比赛事件" description={events.length ? visibleEvents.length + ' 条比赛记录' : undefined} />
        {events.some(({ fact }) => 'Touch' in fact || 'Pass' in fact) &&
          <label className="mb-3 flex items-center gap-2 px-5 text-sm text-muted">
            <input type="checkbox" checked={showContacts} onChange={event => setShowContacts(event.target.checked)} />
            显示普通触球和传球
          </label>}
        <div className="max-h-[470px] overflow-y-auto px-5 pb-5">
          {visibleEvents.length ? [...visibleEvents].reverse().map((event, eventIndex) => <button type="button"
            className="flex w-full items-start gap-3 border-t border-line py-3 text-left text-sm hover:text-accent"
            key={eventIndex}
            onClick={() => {
              const target = fullReplay || details?.simulation === 'Grf'
                ? { ...event.clock, sequence: Number.MAX_SAFE_INTEGER }
                : event.clock
              const after = frames.findIndex(value => compareMatchClocks(value.clock, target) > 0)
              if (frames.length) seek(after < 0 ? frames.length - 1 : Math.max(0, after - 1))
            }}>
            <span className="w-12 shrink-0 font-mono text-accent">{matchClockLabel(event.clock)}</span>
            <span className={'Goal' in event.fact ? 'font-bold text-accent' : 'text-slate-200'}>{eventLabel(event.fact, matchRoster, state)}</span>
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
  const correcting = details.clock.minute === 0 && !details.clock.second && details.plans.length === 2
  const used = fixture.home === plan.teamId ? details.substitutionsHome : details.substitutionsAway
  const viable = correcting ? plan.lineup.substitutes : plan.lineup.substitutes.filter(id => !details.appearances.includes(id))
  const off = plan.lineup.starters.some(entry => entry.athleteId === outgoing) ? outgoing : ''
  const on = viable.includes(incoming) ? incoming : ''
  async function apply() {
    if (!off || !on) return
    const lineup = {
      starters: plan.lineup.starters.map(entry => entry.athleteId === off ? { ...entry, athleteId: on } : entry),
      substitutes: correcting
        ? plan.lineup.substitutes.map(id => id === on ? off : id)
        : plan.lineup.substitutes.filter(id => id !== on),
    }
    const success = await run(send => send(write => new ChangeMatchPlanApi({
      write, matchId: fixture.id, teamId: plan.teamId,
      selection: { tacticId: plan.tactic.id, tacticVersion: plan.tactic.version, lineup },
    })), correcting ? '首发已调整，原首发已回到替补席。' : '换人已生效。')
    if (success) { setOutgoing(''); setIncoming('') }
  }
  return <section className="panel">
    <PanelHeader title={correcting ? '调整首发' : '临场换人'}
      description={correcting ? '首次推进前可交换首发与替补，不占换人名额。' : teamName(state, plan.teamId) + ' · 已用 ' + used + ' / 5'} />
    <div className="grid grid-cols-2 gap-3 px-5 pb-5">
      <label className="space-y-1 text-sm text-muted"><span>换下</span><select className="field" value={off} onChange={event => setOutgoing(event.target.value)}>
        <option value="">选择首发</option>{plan.lineup.starters.map(entry => <option value={entry.athleteId} key={entry.athleteId}>{playerName(roster, entry.athleteId)}</option>)}</select></label>
      <label className="space-y-1 text-sm text-muted"><span>换上</span><select className="field" value={on} onChange={event => setIncoming(event.target.value)}>
        <option value="">选择替补</option>{viable.map(id => <option value={id} key={id}>{playerName(roster, id)}</option>)}</select></label>
      <button className="secondary col-span-2" disabled={busy || !off || !on || (!correcting && used >= 5)} onClick={() => void apply()}>
        {correcting ? '确认调整首发' : '确认换人'}
      </button>
    </div>
  </section>
}
