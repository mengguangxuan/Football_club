import type { DetailedMatch } from '@/objects/matches/matchplay/DetailedMatch'
import { GetMatchApi } from '@/apis/matches/GetMatchApi'
import { GetMatchPlaybackApi } from '@/apis/matches/GetMatchPlaybackApi'
import { GetTeamsApi } from '@/apis/squad/GetTeamsApi'
import type { ManagerPhase } from '@/objects/matches/matchplay/ManagerPhase'
import type { Match } from '@/objects/matches/matchplay/Match'
import type { MatchFrame } from '@/objects/matches/matchplay/field/MatchFrame'
import { useEffect, useRef, useState } from 'react'
import { useCareer, read } from '@/layouts/career'
import { fixturesAt } from '@/layouts/queries'
import { advanceCalendar } from '@/layouts/advanceCalendar'
import { QueryView, useQuery } from '@/system/api/useQuery'
import { matchPath } from '@/navigation'
import { detailsOf, scoreOf, teamName, live, played } from '@/ui/career/matches'
import { Timeline } from '@/ui/career/Timeline'
import { dateTime } from '@/ui/career/date'
import { Kickoff } from './components/Kickoff'
import { Touchline } from './components/Touchline'
import { Playback } from './components/Playback'

const phaseNames: Record<ManagerPhase, string> = {
  PreMatch: '赛前',
  '1stHalf': '上半场',
  HalfTime: '中场休息',
  '2ndHalf': '下半场',
  FullTime: '全场结束',
}

export function MatchCentre({ id }: { id?: string }) {
  const { at, team, busy, run } = useCareer()
  const [record, set] = useState(false)
  const cache = useRef<{ id: string; revision: number; frames: MatchFrame[] } | null>(null)
  const query = useQuery(JSON.stringify([at, team, id]), async () => {
    const [{ games, fixture }, teams] = await Promise.all([
      fixturesAt(at, team),
      new GetTeamsApi(read(at)).send(),
    ])
    const selected = id ? games.find((g) => g.id === id) : (fixture ?? games.at(-1))
    const game = selected ? await new GetMatchApi({ ...read(at), matchId: selected.id }).send() : undefined
    return { games, fixture, teams, game }
  })
  const selectedId = query.state.status === 'ready' ? query.state.data.game?.id : undefined
  useEffect(() => {
    if (!id && selectedId) location.replace(matchPath(selectedId))
  }, [id, selectedId])
  return (
    <QueryView query={query}>
      {({ games, fixture, teams, game }) => {
        const score = scoreOf(game),
          detail = detailsOf(game)
        const title = (m: Match) => teamName(teams, m.home) + ' VS ' + teamName(teams, m.away)
        return (
          <div className="space-y-5">
            <select
              aria-label="选择场次"
              className="field max-w-full"
              value={game?.id ?? ''}
              onChange={(e) => (location.hash = matchPath(e.target.value))}
            >
              {!game && <option value="">选择场次</option>}
              {games.map((m) => (
                <option key={m.id} value={m.id}>
                  {dateTime(m.kickoff)} · {title(m)} {played(m) ? '已结束' : ''}
                </option>
              ))}
            </select>
            {game ? (
              <>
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
                    <span className="mx-3 text-accent">
                      {score ? score.homeGoals + ' : ' + score.awayGoals : 'VS'}
                    </span>{' '}
                    {teamName(teams, game.away)}
                  </h2>
                  {played(game) && detail && (
                    <a className="primary" href={matchPath(game.id) + '/analysis?revision=' + at.revision}>
                      赛后复盘
                    </a>
                  )}
                </header>
                {'Scheduled' in game.state &&
                  (fixture?.id !== game.id ? (
                    <p>请先完成此前赛程。</p>
                  ) : Date.parse(at.instant) === Date.parse(game.kickoff) ? (
                    <Kickoff game={game} />
                  ) : (
                    <button
                      className="primary"
                      disabled={busy}
                      onClick={() =>
                        run((send) => advanceCalendar(at, team, game.kickoff, send), '已抵达比赛日')
                      }
                    >
                      推进到开球
                    </button>
                  ))}
                {live(game) && detail && (
                  <Touchline detail={detail} matchId={game.id} record={record} toggle={() => set(!record)} />
                )}
                {detail && (
                  <div className="grid gap-4 lg:grid-cols-[2fr_1fr]">
                    <Replay game={game} detail={detail} cache={cache} />
                    <Timeline detail={detail} teams={teams} />
                  </div>
                )}
              </>
            ) : (
              <p>暂无对应比赛</p>
            )}
          </div>
        )
      }}
    </QueryView>
  )
}

function Replay({
  game,
  detail,
  cache,
}: {
  game: Match
  detail: DetailedMatch
  cache: React.RefObject<{ id: string; revision: number; frames: MatchFrame[] } | null>
}) {
  const {
    at: { worldId, revision },
  } = useCareer()
  const query = useQuery(JSON.stringify([game.id, revision]), async () => {
    const old = cache.current
    const previous = old?.id === game.id && old.revision <= revision ? old : null
    if (previous?.revision === revision) return previous.frames
    const rows = await new GetMatchPlaybackApi({
      worldId,
      matchId: game.id,
      afterRevision: previous?.revision ?? -1,
      throughRevision: revision,
    }).send()
    const frames = [...(previous?.frames ?? []), ...rows]
    if (cache.current === old) cache.current = { id: game.id, revision, frames }
    return frames
  })
  return (
    <div className="panel p-4">
      <QueryView query={query}>
        {(frames) => <Playback frames={frames} home={game.home} detail={detail} />}
      </QueryView>
    </div>
  )
}
