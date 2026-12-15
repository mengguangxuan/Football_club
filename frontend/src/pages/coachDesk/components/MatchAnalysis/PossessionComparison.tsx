import type { TeamPossessionStats } from '../../../../apis/matches/objects/matchPlayerAnalysis'
import type { CareerState } from '../../../../apis/career/objects/career'
import { teamName } from '../../functions/football'

export function PossessionComparison({ teams, state }: { teams: TeamPossessionStats[]; state: CareerState }) {
  const [home, away] = teams
  if (!home || !away || home.steps + away.steps === 0) {
    return <p className="text-xs text-muted">缺少完整的逐步控球记录，无法比较两队控球回合。</p>
  }
  const share = Math.round(home.steps * 100 / (home.steps + away.steps))
  return <figure aria-label="控球回合" className="space-y-2">
    <figcaption className="grid grid-cols-[1fr_auto_1fr] items-center gap-2 font-semibold">
      <span>{teamName(state, home.teamId)} <span className="text-accent">{share}%</span></span>
      <span className="text-xs text-muted">控球率</span>
      <span className="text-right"><span className="text-sky-300">{100 - share}%</span> {teamName(state, away.teamId)}</span>
    </figcaption>
    <div className="h-2 overflow-hidden rounded-full bg-sky-300">
      <div className="h-full bg-accent" style={{ width: `${share}%` }} />
    </div>
    <div className="flex justify-between gap-3 text-xs text-muted">
      {teams.map(team => <span key={team.teamId}>{team.periods} 个回合 · 运动战失权 {team.turnovers} 次</span>)}
    </div>
    <p className="text-xs text-muted">控球率按双方可归属的回合时长计算，包含回合内的传球飞行时间，扣除死球与尚未确定控球方的时间。</p>
  </figure>
}
