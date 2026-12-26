import type { DetailedMatch } from '@/objects/matches/matchplay/DetailedMatch'
import type { Team } from '@/objects/squad/team/Team'
import type { TimelineFact } from '@/objects/matches/matchplay/timeline/TimelineFact'
import { playerName } from './players'
import { teamName } from './matches'

export function Timeline({ detail, teams }: { detail: DetailedMatch; teams: Team[] }) {
  const name = (id: string) => playerName(detail.participants, id)
  function label(f: TimelineFact) {
    if ('Shot' in f) return name(f.Shot.shooter) + ' 射门'
    if ('Goal' in f) {
      const { teamId, credit } = f.Goal
      return (
        teamName(teams, teamId) +
        ' 进球 ' +
        (!credit
          ? ''
          : 'ScoredBy' in credit
            ? name(credit.ScoredBy.athleteId)
            : name(credit.OwnGoalBy.athleteId) + '（乌龙）')
      )
    }
    if ('Foul' in f) return name(f.Foul.offender) + ' 犯规'
    if ('CardShown' in f)
      return name(f.CardShown.athleteId) + (f.CardShown.color === 'Red' ? ' 红牌' : ' 黄牌')
    if ('MatchPlan' in f)
      return teamName(teams, f.MatchPlan.teamId) + ' 调整战术 v' + f.MatchPlan.tactic.version
    if ('Substitution' in f)
      return (
        f.Substitution.outgoing.map(name).join('、') +
        ' ↓ ' +
        f.Substitution.incoming.map(name).join('、') +
        ' ↑'
      )
    return 'HalfTime' in f ? '中场休息' : '全场结束'
  }
  return (
    <section className="panel p-5">
      <h3>比赛记录</h3>
      <ol className="mt-3 max-h-96 overflow-auto text-sm">
        {!detail.events.length && <li>暂无事件</li>}
        {detail.events.map(({ clock, fact }) => (
          <li className={'border-t border-line py-2 ' + ('Goal' in fact ? 'bg-accent-soft px-2 font-bold text-accent' : '')} key={clock.matchTimeMs + '-' + clock.sequence}>
            <span className="mr-3 text-accent">{Math.floor(clock.matchTimeMs / 60000)}′</span>
            {label(fact)}
          </li>
        ))}
      </ol>
    </section>
  )
}
