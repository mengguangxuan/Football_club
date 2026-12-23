import type { ManagerPhase } from '@/objects/matches/matchplay/ManagerPhase'
import type { Match } from '@/objects/matches/matchplay/Match'
import { useCareer } from '@/layouts/career'
import { matchPath } from '@/navigation'
import { detailsOf, scoreOf, teamName, played } from '@/ui/career/matches'
import { dateTime } from '@/ui/career/date'
import type { Team } from '@/objects/squad/team/Team'

const phaseNames: Record<ManagerPhase, string> = {
  PreMatch: '赛前',
  '1stHalf': '上半场',
  HalfTime: '中场休息',
  '2ndHalf': '下半场',
  FullTime: '全场结束',
}
export function MatchHeader({ game, teams }: { game: Match; teams: Team[] }) {
  const { at } = useCareer()
  const score = scoreOf(game),
    detail = detailsOf(game)
  return (
    <header className="panel space-y-2 p-6 text-center">
      <p className="eyebrow">
        {dateTime(game.kickoff)} ·{' '}
        {detail
          ? phaseNames[detail.phase] + ' ' + Math.floor(detail.clock.matchTimeMs / 60000) + '′'
          : played(game)
            ? '简赛完场'
            : '未开赛'}
      </p>
      <h2 className="text-xl font-bold">
        {teamName(teams, game.home)}{' '}
        <span className="mx-3 text-accent">{score ? score.homeGoals + ' : ' + score.awayGoals : 'VS'}</span>{' '}
        {teamName(teams, game.away)}
      </h2>
      {played(game) && detail && (
        <a className="primary" href={matchPath(game.id) + '/analysis?revision=' + at.revision}>
          赛后复盘
        </a>
      )}
    </header>
  )
}
