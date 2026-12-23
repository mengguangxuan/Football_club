import { useCareer } from '@/layouts/career'
import { matchPath } from '@/navigation'
import { QueryView } from '@/system/api/useQuery'
import { teamName } from '@/ui/career/matches'
import { useMatchAnalysis } from './hooks/useMatchAnalysis'
import { Overview } from './components/Overview'
import { TeamReview } from './components/TeamReview'
import { Players } from './components/Players'
import { ReportHeader } from '@/pages/matchAnalysis/components/ReportHeader'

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
          const { teamIds } = report
          const side = params.has('side') ? Number(params.get('side') === '1') : Number(teamIds[1] === team)
          const names = teamIds.map((t) => teamName(teams, t))
          const link = (v: string, i = side) =>
            matchPath(id) + '/analysis?revision=' + revision + '&view=' + v + '&side=' + i
          const shots = params.get('shots') === '1'
          return (
            <>
              <ReportHeader report={report} names={names} view={view} link={link} coverage={coverage} />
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
