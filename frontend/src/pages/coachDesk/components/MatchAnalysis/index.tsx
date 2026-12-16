import { PlayerReview } from './PlayerReview'
import { AnalysisNavigation } from './AnalysisNavigation'
import { Overview } from './Overview'
import { TeamReview } from './TeamReview'
import { Insights } from './Insights'
import type { CareerState } from '../../../../apis/career/objects/career'
import type { Fixture } from '../../../../apis/matches/objects/match'
import { detailsOf, scoreOf, teamName } from '../../functions/football'
import { Empty, PanelHeader } from '../Visuals'
import { PossessionComparison } from './PossessionComparison'
import { useMatchAnalysis } from './hooks/useMatchAnalysis'

export function MatchAnalysis({ worldId, fixture, state, teamId }: {
  worldId: string; fixture: Fixture; state: CareerState; teamId: string
}) {
  const { view, setView, load, players, side, selected, selectTeam, selectPlayer, retry } = useMatchAnalysis(worldId, fixture.id, teamId)
  const detail = detailsOf(fixture)
  const roster = detail?.participants ?? state.athletes
  const team = load.status === 'ready' ? load.teams.find(t => t.teamId === side) : undefined
  const shots = detail?.shotTrackingComplete === true
  const score = scoreOf(fixture)
  const goals = side === fixture.home ? score?.homeGoals : score?.awayGoals
  const ownGoals = detail?.events.filter(({ fact }) => 'Goal' in fact && fact.Goal.teamId === side &&
    fact.Goal.credit && 'OwnGoalBy' in fact.Goal.credit).length ?? 0

  return <section className="panel min-w-0">
    <PanelHeader title="赛后分析" />
    <div className="space-y-4 px-5 pb-5">
      {load.status === 'loading' && <p role="status" className="text-sm text-muted">正在加载球员数据…</p>}
      {load.status === 'error' && <div role="alert" className="flex flex-wrap items-center gap-3 text-sm">
        <span>{load.message}</span><button type="button" className="secondary" onClick={retry}>重试加载</button>
      </div>}
      {load.status === 'empty' && <Empty>这场比赛只保存了赛果，没有球员统计和站位记录。</Empty>}
      {load.status === 'ready' && <>
        <AnalysisNavigation view={view} setView={setView} matchId={fixture.id} report={load} score={score} />
        {view === '赛后速览' && detail && <>
          <PossessionComparison teams={load.possession} state={state} />
          <Insights team={team} shots={shots} name={teamName(state, side)} />
          <Overview report={load} state={state} detail={detail} />
        </>}
        {view !== '赛后速览' && <div role="group" aria-label="统计球队" className="flex flex-wrap gap-2">
          {[fixture.home, fixture.away].map(id => <button key={id} type="button" aria-pressed={side === id}
            className={side === id ? 'primary' : 'secondary'} onClick={() => selectTeam(id)}>{teamName(state, id)}</button>)}
        </div>}
        {view === '球队分析' && team &&
          <TeamReview team={team} home={side === fixture.home} players={players} roster={roster} shots={shots} />}
        {view === '球员分析' && <PlayerReview team={team} home={side === fixture.home} players={players}
          roster={roster} selected={selected} selectPlayer={selectPlayer} totalGoals={(goals ?? 0) - ownGoals} shots={shots} />}
        {view === '赛后速览' && detail?.contactTrackingComplete !== true &&
          <p className="text-xs text-muted">缺少完整的触球和裁判记录，区域统计与出牌数据可能不可用。</p>}
        {detail?.contactTrackingComplete !== true && players.some(player => player.passing) &&
          <p className="text-xs text-muted">本场触球记录可能不完整，传球统计仅覆盖已记录的部分。</p>}
        {view === '球员分析' && ownGoals > 0 && <p className="text-xs text-muted">本队另有 {ownGoals} 球来自对方乌龙。</p>}
        {detail?.simulation === 'Grf' && detail.shotTrackingComplete !== true &&
          load.players.some(player => player.recordedShots !== null) &&
          <p className="text-xs text-muted">本场只保存了部分时段的射门，表格显示已记录次数。</p>}
        <p className="text-xs text-muted">关键传球统计直接形成队友射门的最后一传。该次射门直接得分时，传球人另记一次助攻。补射和中途折射不算直接助攻。</p>
        <p className="text-xs text-muted">「—」表示证据不足。记录不完整时只显示已确认的次数。</p>
      </>}
    </div>
  </section>
}
