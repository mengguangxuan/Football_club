import type { MatchReport, TeamAnalysis } from '../../../../apis/matches/objects/matchPlayerAnalysis'
import type { MatchDetails } from '../../../../apis/matches/objects/match'
import type { CareerState } from '../../../../apis/career/objects/career'
import { eventLabel, matchClockLabel, teamName } from '../../functions/football'
import { ratio, teamTotal, territory } from './metrics'

export function Overview({ report, state, detail }: { report: MatchReport; state: CareerState; detail: MatchDetails }) {
  const [home, away] = report.teams
  if (!home || !away) return null
  const rows = (t: TeamAnalysis, other: TeamAnalysis) => {
    const players = report.players.filter(p => p.teamId === t.teamId)
    const f = t.field
    const attempts = teamTotal(players, p => p.passing ? p.passing.attempts - p.passing.unresolved : null)
    const completed = teamTotal(players, p => p.passing?.completed ?? null)
    return [
      t.halfTimeGoals, teamTotal(players, p => p.recordedShots),
      f ? ratio(f.boxShots, f.locatedShots) : null,
      teamTotal(players, p => p.assists), teamTotal(players, p => p.keyPasses), teamTotal(players, p => p.passing?.attempts ?? null), completed,
      attempts && completed != null ? ratio(completed, attempts) : null,
      f && other.field ? ratio(territory(f), territory(f) + territory(other.field)) : null,
      teamTotal(players, p => p.interceptions), f?.fouls, f ? f.yellows + ' / ' + f.reds : null, t.cornerSetups,
      teamTotal(players, p => p.recoveries), t.losses?.length, detail.shotTrackingComplete ? t.losses?.filter(l => l.shots.length).length : null,
    ]
  }
  const left = rows(home, away)
  const right = rows(away, home)
  const labels = ['半场进球', '射门', '禁区内射门占比', '助攻', '关键传球', '传球总数', '传球成功次数', '传球成功率', '场势 · 前场三区触球份额',
    '拦截', '犯规', '黄牌 / 红牌', '已定位角球准备', '夺回球权', '运动战失权', '失权后被射门的回合']
  const events = detail.events.filter(e => 'Goal' in e.fact || 'Substitution' in e.fact || 'CardShown' in e.fact)
  return <div className="grid gap-5 lg:grid-cols-2">
    <section>
      <div className="flex items-center justify-between gap-2 pb-3 font-bold">
        <span>{teamName(state, home.teamId)}</span>
        <strong className="whitespace-nowrap text-2xl tabular-nums text-accent">{detail.score.homeGoals} – {detail.score.awayGoals}</strong>
        <span className="text-right">{teamName(state, away.teamId)}</span>
      </div>
      {labels.map((label, i) => <div key={label} className="flex justify-between gap-2 border-t border-line py-1.5 text-sm tabular-nums">
        <b>{left[i] ?? '—'}</b><span className="text-center text-muted">{label}</span><b>{right[i] ?? '—'}</b>
      </div>)}
      <p className="mt-2 text-xs text-muted">场势按两队进攻三区触球数分配。角球只计球位可确认的连续准备阶段。传球成功率剔除中断和未判定的传球。</p>
    </section>
    <section>
      <h3 className="mb-3 font-semibold">关键时刻</h3>
      <ol className="max-h-80 space-y-2 overflow-auto text-sm">
        {events.map(({ clock, fact }, i) => <li className="flex gap-3 rounded-lg bg-inset p-3" key={i}>
          <span className="shrink-0 font-mono text-accent">{matchClockLabel(clock)}</span>
          {eventLabel(fact, detail.participants, state)}
        </li>)}
      </ol>
      {!events.length && <p className="text-sm text-muted">没有记录进球、换人或出牌。</p>}
      <p className="mt-3 text-xs text-muted">单场样本仅反映本场表现。射正、扑救、越位和对抗结果未记录。破折号表示证据不足或没有可计算的分母。</p>
    </section>
  </div>
}
