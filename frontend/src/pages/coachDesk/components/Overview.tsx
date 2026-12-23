import type { Athlete } from '@/objects/athlete/athlete/Athlete'
import type { BoardAmbition } from '@/objects/squad/team/BoardAmbition'
import type { CompetitionSeason } from '@/objects/competition/CompetitionSeason'
import type { Lineup } from '@/objects/matches/matchplay/lineup/Lineup'
import type { Match } from '@/objects/matches/matchplay/Match'
import type { Standing } from '@/objects/competition/Standing'
import type { Tactic } from '@/objects/matches/tactics/Tactic'
import type { Team } from '@/objects/squad/team/Team'
import type { TrainingSession } from '@/objects/training/training/TrainingSession'
import { trainingLabel } from '@/ui/career/trainingLabel'
import { Crest } from '@/ui/club/Crest'
import { dateTime, dateLabel, clockLabel } from '@/ui/career/date'
import { teamName, live, played, scoreOf } from '@/ui/career/matches'
import { formationMarkers } from '@/ui/pitch/formationMarkers'
import { Pitch } from '@/ui/pitch/Pitch'
import { PanelHeader } from '@/ui/career/PanelHeader'
import { Empty } from '@/ui/career/Empty'
import type { DeskPage } from '@/navigation'
const boardGoals: Record<BoardAmbition, string> = {
  AvoidRelegation: '保级',
  MidTable: '稳居联赛中游',
  ChallengeForTitle: '争夺联赛冠军',
}

interface OverviewProps {
  teams: Team[]
  games: Match[]
  season?: CompetitionSeason
  training: TrainingSession[]
  now: string
  team: string
  fixture?: Match
  tactic?: Tactic
  lineup?: Lineup
  roster: Athlete[]
  standings: Standing[] | null
  standingsError: boolean
  navigate: (page: DeskPage) => void
  onContinue: () => void
  busy: boolean
}

export function Overview(props: OverviewProps) {
  const {
    teams,
    games,
    season,
    training,
    now,
    team,
    fixture,
    tactic,
    lineup,
    roster,
    standings,
    standingsError,
    navigate,
    onContinue,
    busy,
  } = props
  const upcoming = games.filter((match) => !played(match))
  const recent = games.filter(played).slice(-5)
  const position = standings ? standings.findIndex((row) => row.teamId === team) + 1 : 0
  const standing = standings?.find((row) => row.teamId === team)
  const session = training.find((item) => item.teamId === team && 'Scheduled' in item.state)
  const board = teams.find((item) => item.id === team)?.board
  const avg = roster.length
    ? Math.round(roster.reduce((sum, player) => sum + player.condition.fitness, 0) / roster.length)
    : 0

  return (
    <div className="space-y-5">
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

      {board && (
        <section className="panel flex flex-wrap items-center justify-between gap-2 px-5 py-3.5 text-sm">
          <div className="flex flex-wrap items-center gap-x-3 gap-y-1">
            <h2 className="text-muted">董事会目标</h2>
            <span className="font-bold text-accent">{boardGoals[board.ambition]}</span>
          </div>
          <p className="text-muted">主席 · {board.chairperson}</p>
        </section>
      )}

      <div className="grid gap-5 xl:grid-cols-[1.55fr_1fr]">
        <section className="panel">
          <PanelHeader
            title="赛前战术板"
            description={tactic ? '基准站位 · 当前首发草案' : undefined}
            action={
              <button className="secondary" onClick={() => navigate('tactics')}>
                编辑战术
              </button>
            }
          />
          <div className="px-5 pb-5">
            {tactic && lineup ? (
              <Pitch markers={formationMarkers(tactic, lineup, roster)} />
            ) : (
              <Empty>保存战术后即可查看站位。</Empty>
            )}
          </div>
        </section>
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
      </div>

      <div className="grid gap-5 lg:grid-cols-2">
        <section className="panel">
          <PanelHeader
            title="近期赛程"
            action={
              <button className="secondary" onClick={() => navigate('match')}>
                比赛中心
              </button>
            }
          />
          <div className="space-y-2 px-5 pb-5">
            {upcoming.slice(0, 3).map((match) => {
              const opponent = match.home === team ? match.away : match.home
              return (
                <div key={match.id} className="flex items-center gap-3 rounded-lg bg-inset px-3 py-2.5">
                  <Crest id={opponent} size="sm" />
                  <span className="flex-1 text-sm font-semibold">{teamName(teams, opponent)}</span>
                  <span className="text-sm text-muted">
                    {dateTime(match.kickoff)} · {match.home === team ? '主' : '客'}
                  </span>
                </div>
              )
            })}
            {upcoming.length === 0 && <Empty>本赛季暂无后续赛程。</Empty>}
          </div>
        </section>
        <section className="panel">
          <PanelHeader
            title="下一次训练"
            action={
              <button className="secondary" onClick={() => navigate('training')}>
                训练日程
              </button>
            }
          />
          <div className="px-5 pb-5">
            {session ? (
              <div className="rounded-xl bg-inset p-4">
                <div className="font-bold">{trainingLabel(session.content)}</div>
                <div className="mt-1 text-sm text-muted">
                  {dateTime(session.startsAt)} · {session.participants.length} 人
                </div>
              </div>
            ) : (
              <Empty>还没有待完成的训练。</Empty>
            )}
          </div>
        </section>
      </div>
    </div>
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

function Metric({ label, value, detail }: { label: string; value: React.ReactNode; detail: string }) {
  return (
    <article className="panel p-4">
      <h2 className="text-sm font-semibold text-muted">{label}</h2>
      <div className="mt-2 flex h-8 items-center text-2xl leading-none font-bold tabular-nums">{value}</div>
      <div className="mt-2 text-xs text-muted">{detail}</div>
    </article>
  )
}
