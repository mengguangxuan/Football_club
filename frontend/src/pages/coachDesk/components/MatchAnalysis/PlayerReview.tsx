import type { MatchPlayerAnalysis, TeamAnalysis } from '../../../../apis/matches/objects/matchPlayerAnalysis'
import type { Athlete } from '../../../../apis/squad/objects/squad'
import { playerName } from '../../functions/football'
import { PlayerHeatmap } from './PlayerHeatmap'
import { PlayerStatsTable } from './PlayerStatsTable'
import { PassDistribution } from './PassDistribution'
import { Breakdown } from './Breakdown'

export function PlayerReview({ players, selected, roster, totalGoals, selectPlayer, team, home, shots }: {
  players: MatchPlayerAnalysis[]; selected?: MatchPlayerAnalysis; roster: Athlete[]; totalGoals: number
  selectPlayer: (id: string) => void; team?: TeamAnalysis; home: boolean; shots: boolean
}) {
  return <>
    <PlayerStatsTable players={players} roster={roster} selectedId={selected?.athleteId}
      totalGoals={totalGoals} selectPlayer={selectPlayer} />
    <div className="grid items-start gap-6 lg:grid-cols-[minmax(0,1fr)_minmax(0,1.2fr)]">
      {selected && <PlayerHeatmap name={playerName(roster, selected.athleteId)} heatmap={selected.heatmap} />}
      {selected?.passing && <PassDistribution name={playerName(roster, selected.athleteId)}
        passing={selected.passing} roster={roster} />}
    </div>
    {selected && <section className="space-y-3">
      <h3 className="font-semibold">{playerName(roster, selected.athleteId)} · 进阶数据</h3>
      <Breakdown field={selected.field} player={selected} home={home} shots={shots}
        losses={team?.losses?.filter(l => l.turnover.before.lastController === selected.athleteId)} />
    </section>}
    <p className="text-xs text-muted">传球成功率按队友接到的次数除以已判定次数计算。中断和未判定的传球只计入传球总数。选择球员可查看实际接球队友。</p>
    <p className="text-xs text-muted">传球失权只计传球后确认易主的回合。拦截还需夺球队员主动触球，单纯折射不计。</p>
  </>
}
