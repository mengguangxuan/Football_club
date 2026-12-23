import type { MatchReport } from '@/objects/matches/apiTypes/MatchReport'

function download(report: MatchReport) {
  const url = URL.createObjectURL(new Blob([JSON.stringify(report)], { type: 'application/json' }))
  const a = document.createElement('a')
  a.href = url
  a.download = report.matchId + '-' + report.revision + '.json'
  a.click()
  setTimeout(() => URL.revokeObjectURL(url), 1000)
}
export function ReportHeader({
  report,
  names,
  view,
  link,
  coverage,
}: {
  report: MatchReport
  names: string[]
  view: string | null
  link: (view: string) => string
  coverage: Record<string, unknown>
}) {
  const { score, halfTime } = report
  return (
    <>
      {' '}
      <header className="panel p-6 text-center">
        <h2 className="text-xl font-bold">
          {names[0]}{' '}
          <span className="mx-3 text-accent">
            {score.homeGoals} : {score.awayGoals}
          </span>{' '}
          {names[1]}
        </h2>
        <p className="mt-2 text-sm text-muted">
          半场 {halfTime.homeGoals} : {halfTime.awayGoals} · 报告版本 {report.revision}
        </p>
      </header>
      <nav className="flex flex-wrap gap-2">
        {[
          ['overview', '赛后速览'],
          ['team', '球队分析'],
          ['players', '球员分析'],
        ].map(([v, label]) => (
          <a key={v} className={v === (view ?? 'overview') ? 'primary' : 'secondary'} href={link(v)}>
            {label}
          </a>
        ))}
        <button className="secondary" onClick={() => download(report)}>
          导出 JSON
        </button>
      </nav>
      <details className="break-words text-xs text-muted">
        <summary>统计覆盖 · 部分覆盖的 0 仅指已记录 0 次，— 表示无有效分母</summary>
        {Object.entries(coverage).map(([key, value]) => (
          <span key={key}>
            {key}（{value === 'complete' ? '完整' : value === 'partial' ? '部分' : '未知'}）　
          </span>
        ))}
      </details>
    </>
  )
}
