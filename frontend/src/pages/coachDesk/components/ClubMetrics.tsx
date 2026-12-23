import { played, scoreOf } from '@/ui/career/matches'
import { type OverviewProps } from '@/pages/coachDesk/objects/OverviewProps'

export function ClubMetrics({
  team,
  games,
  standings,
  roster,
  season,
}: Pick<OverviewProps, 'team' | 'games' | 'standings' | 'roster' | 'season'>) {
  const recent = games.filter(played).slice(-5)
  const position = standings ? standings.findIndex((row) => row.teamId === team) + 1 : 0
  const standing = standings?.find((row) => row.teamId === team)
  const avg = roster.length
    ? Math.round(roster.reduce((sum, player) => sum + player.condition.fitness, 0) / roster.length)
    : 0
  return (
    <section aria-label="俱乐部数据" className="grid grid-cols-2 gap-3 lg:grid-cols-4">
      <Metric
        label="联赛排名"
        value={position ? String(position).padStart(2, '0') : '—'}
        detail={season?.name ?? '当前暂无赛事'}
      />
      <Metric
        label="联赛积分"
        value={standing?.points.toString() ?? '—'}
        detail={standing ? '已赛 ' + standing.played + ' 场' : '等待积分数据'}
      />
      <Metric label="阵容体能" value={avg + '%'} detail={roster.length + ' 名一线队球员'} />
      <Metric
        label="近期战绩"
        detail={'最近 ' + recent.length + ' 场'}
        value={
          recent.length ? (
            <span className="flex gap-1.5">
              {recent.map((match) => {
                const score = scoreOf(match)!
                const diff = (score.homeGoals - score.awayGoals) * (match.home === team ? 1 : -1)
                return (
                  <span
                    className={`grid size-7 place-items-center rounded-md text-xs font-bold ${diff > 0 ? 'bg-accent-soft text-accent' : diff < 0 ? 'bg-[#40292d] text-rose-action' : 'bg-[#2b3541] text-muted'}`}
                    key={match.id}
                  >
                    {diff > 0 ? '胜' : diff < 0 ? '负' : '平'}
                  </span>
                )
              })}
            </span>
          ) : (
            '—'
          )
        }
      />
    </section>
  )
}
function Metric({ label, value, detail }: { label: string; value: React.ReactNode; detail: string }) {
  return (
    <article className="panel p-4">
      <h2 className="text-sm font-semibold text-muted">{label}</h2>
      <div className="mt-2 flex h-8 items-center text-2xl leading-none font-bold tabular-nums">{value}</div>
      <div className="mt-2 text-xs text-muted">{detail}</div>
    </article>
  )
}
