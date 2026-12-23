import type { Team } from '@/objects/squad/team/Team'
import { Crest } from '@/ui/club/Crest'
import { dateLabel, clockLabel } from '@/ui/career/date'
import { teamName, live, scoreOf } from '@/ui/career/matches'
import { Empty } from '@/ui/career/Empty'
import { type OverviewProps } from '@/pages/coachDesk/objects/OverviewProps'

export function NextMatch({
  season,
  fixture,
  teams,
  now,
  busy,
  onContinue,
}: Pick<OverviewProps, 'season' | 'fixture' | 'teams' | 'now' | 'busy' | 'onContinue'>) {
  return (
    <section className="overflow-hidden rounded-2xl border border-[#304439] bg-[linear-gradient(115deg,#17242c,#172821_62%,#202c25)]">
      <div className="flex flex-wrap items-center justify-between gap-3 border-b border-white/10 px-5 py-3.5 sm:px-6">
        <h2 className="eyebrow text-[#bcd4b5]">{fixture && live(fixture) ? '比赛进行中' : '下一场比赛'}</h2>
        {season && <span className="text-sm text-[#c1d1c3]">{season.name}</span>}
      </div>
      {fixture ? (
        <>
          <div className="mx-auto grid max-w-[690px] grid-cols-[1fr_auto_1fr] items-center gap-4 px-4 py-6 text-center sm:gap-10 sm:px-8">
            <FixtureTeam teams={teams} team={fixture.home} badge="主场" />
            <div className="min-w-0">
              <div className="font-mono text-3xl leading-none font-bold tracking-[-0.08em] text-accent sm:text-[42px]">
                {live(fixture)
                  ? scoreOf(fixture)?.homeGoals + ' : ' + scoreOf(fixture)?.awayGoals
                  : clockLabel(fixture.kickoff)}
              </div>
              <p className="mt-2 text-xs text-[#c1d1c3] sm:text-sm">
                {dateLabel(fixture.kickoff, { weekday: 'short' })}
              </p>
            </div>
            <FixtureTeam teams={teams} team={fixture.away} badge="客场" />
          </div>
          <div className="flex flex-wrap items-center justify-between gap-3 border-t border-white/10 px-5 py-3.5 sm:px-6">
            <div className="flex items-center gap-2 text-sm text-[#c1d1c3]">
              <span className="grid size-6 place-items-center rounded-md bg-white/8 text-base" aria-hidden>
                ◷
              </span>
              {live(fixture)
                ? '从最新战术局面继续'
                : now < fixture.kickoff
                  ? '赛前准备'
                  : '双方阵容就绪后可开球'}
            </div>
            <button className="primary" type="button" disabled={busy} onClick={onContinue}>
              {live(fixture) || now >= fixture.kickoff ? '进入比赛中心' : '推进至比赛日'}
            </button>
          </div>
        </>
      ) : (
        <div className="px-5 py-6">
          <Empty>当前没有待踢的比赛。</Empty>
        </div>
      )}
    </section>
  )
}
function FixtureTeam({ teams, team, badge }: { teams: Team[]; team: string; badge: string }) {
  return (
    <div className="min-w-0">
      <Crest id={team} size="lg" />
      <div className="mt-2 text-sm font-bold text-white sm:text-xl">{teamName(teams, team)}</div>
      <div className="mt-1 text-xs text-[#aabdaf]">{badge}</div>
    </div>
  )
}
