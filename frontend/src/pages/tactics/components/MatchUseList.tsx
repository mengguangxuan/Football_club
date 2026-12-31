import type { MatchPlanUse } from '@/objects/matches/apiTypes/MatchPlanUse'
import type { PlanUsage } from '@/objects/matches/apiTypes/PlanUsage'
import type { MatchClock } from '@/objects/matches/matchplay/timeline/MatchClock'
import type { Team } from '@/objects/squad/team/Team'
import type { TeamId } from '@/objects/squad/team/TeamId'
import { dateLabel } from '@/ui/career/date'
import { teamName } from '@/ui/career/matches'

function clock({ matchTimeMs, sequence }: MatchClock) {
  const minutes = Math.floor(matchTimeMs / 60000)
  const seconds = Math.floor(matchTimeMs / 1000) % 60
  const ms = matchTimeMs % 1000
  const time = [minutes, seconds].map(value => String(value).padStart(2, '0')).join(':')
  return <span title={'比赛事件序号 ' + sequence}>{time}{ms ? '.' + String(ms).padStart(3, '0') : ''}</span>
}

function Usage({ usage }: { usage: PlanUsage }) {
  if ('NoDetail' in usage) return <p className="text-muted">缺少比赛详情，无法核实战术版本。</p>
  if ('Registered' in usage) return <p>V{usage.Registered.tactic.version} 已报名，尚未开球</p>
  const { intervals, pending, phase } = usage.Played
  return (
    <>
      {intervals.map(({ tactic, from, until, active }) => (
        <p key={from.matchTimeMs + '-' + from.sequence} className="tabular-nums">
          <strong className="mr-2 text-accent">V{tactic.version}</strong>
          {clock(from)} – {clock(until)}
          {from.matchTimeMs === until.matchTimeMs && <span>（事件 {from.sequence} 至 {until.sequence}）</span>}
          {active && <span className="ml-2 text-xs text-accent">{phase === 'HalfTime' ? '中场 · ' : ''}当前生效</span>}
        </p>
      ))}
      {pending && <p className="text-amber-300">V{pending.version} 调整待确认</p>}
    </>
  )
}

export function MatchUseList({ rows, teams, teamId }: { rows: MatchPlanUse[]; teams: Team[]; teamId: TeamId }) {
  const confirmed = rows.filter(row => 'Played' in row.usage && row.usage.Played.intervals.length > 0).length
  const unknown = rows.filter(row => 'NoDetail' in row.usage).length
  return (
    <div aria-live="polite">
      <p className="mb-2 text-xs text-muted">已核实生效 {confirmed} 场{unknown > 0 && ' · 缺少详情 ' + unknown + ' 场'}</p>
      <ol className="max-h-72 overflow-auto">
        {rows.slice().reverse().map(({ matchId, kickoff, home, away, usage }) => (
          <li key={matchId} className="space-y-1 border-t border-line py-3">
            <p className="text-xs text-muted">
              {dateLabel(kickoff, { year: 'numeric', hour: '2-digit', minute: '2-digit', hourCycle: 'h23' })}
              {' · '}{home === teamId ? '主场' : '客场'}对 {teamName(teams, home === teamId ? away : home)}
            </p>
            <Usage usage={usage} />
          </li>
        ))}
      </ol>
    </div>
  )
}
