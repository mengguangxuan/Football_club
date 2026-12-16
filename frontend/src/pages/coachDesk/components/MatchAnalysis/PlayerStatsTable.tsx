import type { MatchPlayerAnalysis } from '../../../../apis/matches/objects/matchPlayerAnalysis'
import type { Athlete } from '../../../../apis/squad/objects/squad'
import { playerName } from '../../functions/football'
import { Empty } from '../Visuals'

function timeLabel(seconds: number): string {
  const minutes = Math.floor(seconds / 60)
  const remainder = seconds % 60
  return remainder ? `${minutes}′${String(remainder).padStart(2, '0')}″` : `${minutes}′`
}

function metric(value: number | string | null) {
  return value ?? <span title="未记录" aria-label="未记录">—</span>
}

export function PlayerStatsTable({ players, roster, selectedId, totalGoals, selectPlayer }: {
  players: MatchPlayerAnalysis[]; roster: Athlete[]; selectedId?: string; totalGoals: number
  selectPlayer: (id: string) => void
}) {
  if (players.length === 0) return <Empty>该队没有可用的球员统计。</Empty>
  const missingScorers = totalGoals - players.reduce((total, player) => total + player.recordedGoals, 0)

  return <div className="min-w-0">
    <div className="max-h-80 overflow-auto rounded-xl border border-line">
      <table aria-label="球员数据" className="w-full min-w-[66rem] text-sm">
        <thead className="sticky top-0 z-10 bg-inset text-muted">
          <tr>
            <th scope="col" className="px-3 py-2.5 text-left">球员</th>
            <th scope="col" className="px-2 py-2.5 text-right">出场</th>
            <th scope="col" className="px-2 py-2.5 text-right">进球</th>
            <th scope="col" className="px-2 py-2.5 text-right">助攻</th>
            <th scope="col" className="px-2 py-2.5 text-right">关键传球</th>
            <th scope="col" className="px-2 py-2.5 text-right">射门</th>
            <th scope="col" className="px-2 py-2.5 text-right">触球</th>
            <th scope="col" className="px-2 py-2.5 text-right">传球</th>
            <th scope="col" className="px-2 py-2.5 text-right">成功率</th>
            <th scope="col" className="px-3 py-2.5 text-right">夺回球权</th>
            <th scope="col" className="px-2 py-2.5 text-right">传球失权</th>
            <th scope="col" className="px-3 py-2.5 text-right">拦截</th>
            <th scope="col" className="px-2 py-2.5 text-right">体能</th>
          </tr>
        </thead>
        <tbody>
          {players.map(player => {
            const selected = player.athleteId === selectedId
            const passing = player.passing
            const known = passing ? passing.attempts - passing.unresolved : 0
            const goals = missingScorers > 0 ? (player.recordedGoals ? `${player.recordedGoals}+` : null) : player.recordedGoals
            return <tr key={player.athleteId} className={`border-t border-line ${selected ? 'bg-accent-soft' : ''}`}>
              <th scope="row" className="text-left font-medium">
                <button type="button" aria-pressed={selected}
                  className={`block w-full px-3 py-2 text-left hover:text-accent ${selected ? 'text-accent' : ''}`}
                  onClick={() => selectPlayer(player.athleteId)}>{playerName(roster, player.athleteId)}</button>
              </th>
              <td className="px-2 py-2 text-right tabular-nums">{timeLabel(player.playedSeconds)}</td>
              <td className="px-2 py-2 text-right tabular-nums">{metric(goals)}</td>
              <td className="px-2 py-2 text-right tabular-nums">{metric(player.assists)}</td>
              <td className="px-2 py-2 text-right tabular-nums">{metric(player.keyPasses)}</td>
              <td className="px-2 py-2 text-right tabular-nums">{metric(player.recordedShots)}</td>
              <td className="px-2 py-2 text-right tabular-nums">{metric(player.field?.touches ?? null)}</td>
              <td className="px-2 py-2 text-right tabular-nums">{metric(passing?.attempts ?? null)}</td>
              <td className="px-2 py-2 text-right tabular-nums">
                {passing && known > 0
                  ? <span title={`成功 ${passing.completed} / 已判定 ${known}`}>{Math.round(100 * passing.completed / known)}%</span>
                  : <span title="没有可判定的传球">—</span>}
              </td>
              <td className="px-3 py-2 text-right tabular-nums">{metric(player.recoveries)}</td>
              <td className="px-2 py-2 text-right tabular-nums">{metric(player.passLosses)}</td>
              <td className="px-3 py-2 text-right tabular-nums">{metric(player.interceptions)}</td>
              <td className="px-2 py-2 text-right tabular-nums">{metric(player.finalFitness)}</td>
            </tr>
          })}
        </tbody>
      </table>
    </div>
    {missingScorers > 0 && <p className="mt-2 text-xs text-muted">本队有 {missingScorers} 个进球未记录进球者。</p>}
  </div>
}
