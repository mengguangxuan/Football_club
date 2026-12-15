import type { CareerState } from '../../../../apis/career/objects/career'
import type { Fixture } from '../../../../apis/matches/objects/match'
import { detailsOf, playerName, scoreOf, teamName } from '../../functions/football'
import { Empty, PanelHeader } from '../Visuals'
import { PlayerHeatmap } from './PlayerHeatmap'
import { PlayerStatsTable } from './PlayerStatsTable'
import { PassDistribution } from './PassDistribution'
import { PossessionComparison } from './PossessionComparison'
import { useMatchAnalysis } from './hooks/useMatchAnalysis'

export function MatchAnalysis({ worldId, fixture, state, teamId }: {
  worldId: string; fixture: Fixture; state: CareerState; teamId: string
}) {
  const { load, players, side, selected, selectTeam, selectPlayer, retry } = useMatchAnalysis(worldId, fixture.id, teamId)
  const detail = detailsOf(fixture)
  const roster = detail?.participants ?? state.athletes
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
        <PossessionComparison teams={load.possession} state={state} />
        <div role="group" aria-label="统计球队" className="flex flex-wrap gap-2">
          {[fixture.home, fixture.away].map(team => <button key={team} type="button" aria-pressed={side === team}
            className={side === team ? 'primary' : 'secondary'} onClick={() => selectTeam(team)}>{teamName(state, team)}</button>)}
        </div>
        <PlayerStatsTable players={players} roster={roster} selectedId={selected?.athleteId}
          totalGoals={(goals ?? 0) - ownGoals} selectPlayer={selectPlayer} />
        <div className="grid items-start gap-6 lg:grid-cols-[minmax(0,1fr)_minmax(0,1.2fr)]">
          {selected && <PlayerHeatmap name={playerName(roster, selected.athleteId)} heatmap={selected.heatmap} />}
          {selected?.passing && <PassDistribution name={playerName(roster, selected.athleteId)}
            passing={selected.passing} roster={roster} />}
        </div>
        <p className="text-xs text-muted">传球成功率按队友接到的次数除以已判定次数计算。中断和未判定的传球只计入传球总数。选择球员可查看实际接球队友。</p>
        <p className="text-xs text-muted">传球失权只计传球后确认易主的回合。拦截还需夺球队员主动触球，单纯折射不计。</p>
        {detail?.contactTrackingComplete !== true && players.some(player => player.passing) &&
          <p className="text-xs text-muted">本场触球记录可能不完整，传球统计仅覆盖已记录的部分。</p>}
        {ownGoals > 0 && <p className="text-xs text-muted">本队另有 {ownGoals} 球来自对方乌龙。</p>}
        {detail?.simulation === 'Grf' && detail.shotTrackingComplete !== true &&
          load.players.some(player => player.recordedShots !== null) &&
          <p className="text-xs text-muted">本场只保存了部分时段的射门，表格显示已记录次数。</p>}
        <p className="text-xs text-muted">关键传球统计直接形成队友射门的最后一传。该次射门直接得分时，传球人另记一次助攻。补射和中途折射不算直接助攻。</p>
        <p className="text-xs text-muted">「—」表示证据不足。记录不完整时只显示已确认的次数。</p>
      </>}
    </div>
  </section>
}
