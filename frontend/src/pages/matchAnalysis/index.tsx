import type { MatchReport } from '@/objects/matches/apiTypes/MatchReport'
import { useCareer } from '@/layouts/career'
import { matchPath } from '@/navigation'
import { QueryView } from '@/system/api/useQuery'
import { teamName } from '@/ui/career/matches'
import { useMatchAnalysis } from './hooks/useMatchAnalysis'
import { Overview } from './components/Overview'
import { TeamReview } from './components/TeamReview'
import { Players } from './components/Players'

function download(report: MatchReport) {
  const url = URL.createObjectURL(new Blob([JSON.stringify(report)], { type: 'application/json' }))
  const a = document.createElement('a')
  a.href = url
  a.download = report.matchId + '-' + report.revision + '.json'
  a.click()
  setTimeout(() => URL.revokeObjectURL(url), 1000)
}

export function MatchAnalysis({ id, params }: { id: string; params: URLSearchParams }) {
  const { at, team } = useCareer()
  const revision = Number(params.get('revision') ?? at.revision)
  const query = useMatchAnalysis(at.worldId, id, revision)
  const view = params.get('view')
  return (
    <div className="space-y-4">
      <a className="secondary" href={matchPath(id)}>
        ← 返回比赛中心
      </a>
      <QueryView query={query}>
        {(data) => {
          if (!data.review) return <p>{data.message}</p>
          const { review, teams, detail } = data
          const { report, coverage } = review
          const { score, halfTime, teamIds } = report
          const side = params.has('side') ? Number(params.get('side') === '1') : Number(teamIds[1] === team)
          const names = teamIds.map((t) => teamName(teams, t))
          const link = (v: string, i = side) =>
            matchPath(id) + '/analysis?revision=' + revision + '&view=' + v + '&side=' + i
          const shots = params.get('shots') === '1'
          return (
            <>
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
              {(view === 'team' || view === 'players') && (
                <nav>
                  {names.map((name, i) => (
                    <a key={i} className={i === side ? 'primary' : 'secondary'} href={link(view, i)}>
                      {name}
                    </a>
                  ))}
                </nav>
              )}
              {view === 'team' ? (
                <TeamReview
                  key={revision + '-' + side + shots}
                  review={review}
                  detail={detail}
                  side={side}
                  shotsOnly={shots}
                />
              ) : view === 'players' ? (
                <Players key={revision + '-' + side} review={review} detail={detail} side={side} />
              ) : (
                <Overview
                  review={review}
                  detail={detail}
                  teams={teams}
                  link={(i) => link('team', i) + '&shots=1'}
                />
              )}
            </>
          )
        }}
      </QueryView>
    </div>
  )
}
