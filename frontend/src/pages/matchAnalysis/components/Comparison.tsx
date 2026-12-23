import type { Team } from '@/objects/squad/team/Team'
import { teamName } from '@/ui/career/matches'
import { comparison } from '../functions/comparison'
import { seconds } from '../functions/labels'
import type { Review } from '../functions/readReport'

function StatRows({ stats }: { stats: ReturnType<typeof comparison>['全场统计'] }) {
  return (
    <div className="divide-y divide-line text-sm tabular-nums">
      {stats.map(({ label, texts, widths }) => (
        <div key={label} className="grid grid-cols-[1fr_auto_1fr] items-center gap-2 py-2">
          <div className="flex items-center gap-2">
            <span className="min-w-12 text-accent">{texts[0]}</span>
            <div aria-hidden className="hidden h-1 flex-1 overflow-hidden rounded bg-line sm:block">
              <div className="ml-auto h-full rounded bg-accent" style={{ width: widths[0] + '%' }} />
            </div>
          </div>
          <span className="min-w-24 text-center">{label}</span>
          <div className="flex items-center justify-end gap-2">
            <div aria-hidden className="hidden h-1 flex-1 overflow-hidden rounded bg-line sm:block">
              <div className="h-full rounded bg-rose-action" style={{ width: widths[1] + '%' }} />
            </div>
            <span className="min-w-12 text-right text-rose-action">{texts[1]}</span>
          </div>
        </div>
      ))}
    </div>
  )
}

export function Comparison({
  review,
  teams,
  compact = false,
}: {
  review: Review
  teams: Team[]
  compact?: boolean
}) {
  const { report } = review
  const names = report.teamIds.map((id) => teamName(teams, id))
  const stats = comparison(review)
  return (
    <div className="mx-auto max-w-3xl">
      <h3 className="grid grid-cols-[1fr_auto_1fr] items-center gap-3 border-b border-line pb-3 text-sm font-bold">
        <span className="text-accent">{names[0]}</span>
        全场统计
        <span className="text-right text-rose-action">{names[1]}</span>
      </h3>
      <StatRows stats={stats.全场统计} />
      {compact ? (
        <p className="mt-2 text-center text-xs text-muted">
          半场 {report.halfTime.homeGoals} : {report.halfTime.awayGoals} ·
          部分指标仅含已记录事件，详见赛后复盘
        </p>
      ) : (
        <>
          {(['进攻与传球', '防守与纪律'] as const).map((title) => (
            <details key={title} className="border-t border-line">
              <summary className="cursor-pointer py-3 text-sm font-bold">{title}</summary>
              <StatRows stats={stats[title]} />
            </details>
          ))}
          <p className="mt-3 text-xs leading-relaxed text-muted">
            活球 {seconds(report.statistics.openPlayMs)} · 争夺 {seconds(report.statistics.contestedMs)}。
            控球率仅含双方控制时间，传球与传中成功率排除未决次数。扑救包括接住和拨出。
          </p>
        </>
      )}
    </div>
  )
}
