import { Crest } from '@/ui/club/Crest'
import { teamName } from '@/ui/career/matches'
import { PanelHeader } from '@/ui/career/PanelHeader'
import { Empty } from '@/ui/career/Empty'
import { type OverviewProps } from '@/pages/coachDesk/objects/OverviewProps'

export function LeagueTable({
  season,
  standings,
  standingsError,
  teams,
  team,
}: Pick<OverviewProps, 'season' | 'standings' | 'standingsError' | 'teams' | 'team'>) {
  return (
    <section className="panel">
      <PanelHeader title="联赛积分榜" description={season?.name} />
      <div className="px-5 pb-5">
        {standingsError ? (
          <Empty>暂时无法读取积分榜。</Empty>
        ) : !standings ? (
          <p className="py-4 text-sm text-muted">读取积分榜…</p>
        ) : (
          <table className="w-full text-left text-sm">
            <thead className="text-muted">
              <tr>
                <th className="py-2">#</th>
                <th>球队</th>
                <th className="text-center">赛</th>
                <th className="text-center">净胜</th>
                <th className="text-right">分</th>
              </tr>
            </thead>
            <tbody>
              {standings.map((row, index) => (
                <tr
                  key={row.teamId}
                  className={`border-t border-line ${row.teamId === team ? 'font-bold text-accent' : ''}`}
                >
                  <td className="py-3 pr-2 font-mono text-muted">{index + 1}</td>
                  <td className="flex items-center gap-2 py-2">
                    <Crest id={row.teamId} size="sm" />
                    {teamName(teams, row.teamId)}
                  </td>
                  <td className="text-center tabular-nums">{row.played}</td>
                  <td className="text-center tabular-nums">{row.goalsFor - row.goalsAgainst}</td>
                  <td className="text-right tabular-nums">{row.points}</td>
                </tr>
              ))}
            </tbody>
          </table>
        )}
      </div>
    </section>
  )
}
