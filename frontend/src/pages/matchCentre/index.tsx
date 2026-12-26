import { LiveSegment } from './components/LiveSegment'
import { useWatch } from './hooks/useWatch'
import { FinalStats } from './components/FinalStats'
import type { Match } from '@/objects/matches/matchplay/Match'
import type { MatchFrame } from '@/objects/matches/matchplay/field/MatchFrame'
import { useRef, useState } from 'react'
import { useCareer } from '@/layouts/career'
import { advanceCalendar } from '@/layouts/advanceCalendar'
import { QueryView } from '@/system/api/useQuery'
import { matchPath } from '@/navigation'
import { detailsOf, teamName, live, played } from '@/ui/career/matches'
import { Timeline } from '@/ui/career/Timeline'
import { dateTime } from '@/ui/career/date'
import { Kickoff } from './components/Kickoff'
import { Touchline } from './components/Touchline'
import { useFixtures } from '@/pages/matchCentre/hooks/useFixtures'
import { Replay } from '@/pages/matchCentre/components/Replay'
import { MatchHeader } from '@/pages/matchCentre/components/MatchHeader'

export function MatchCentre({ id }: { id?: string }) {
  const { at, team, busy, run } = useCareer()
  const [record, set] = useState(false)
  const cache = useRef<{ id: string; revision: number; frames: MatchFrame[] } | null>(null)
  const query = useFixtures(id)
  const viewing = useWatch(id, query.state.status === 'ready' ? query.state.data.game : undefined)
  return (
    <QueryView query={query}>
      {({ games, fixture, teams, game }) => {
        const detail = detailsOf(game)
        if (game && detail && viewing.segment?.id === game.id) {
          return (
            <LiveSegment
              key={at.revision}
              {...viewing}
              segment={viewing.segment}
              game={game}
              detail={detail}
              teams={teams}
            />
          )
        }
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
                <MatchHeader game={game} teams={teams} />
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
                        run((send) => advanceCalendar(at, team, { until: game.kickoff }, send), '已抵达比赛日')
                      }
                    >
                      推进到开球
                    </button>
                  ))}
                {live(game) && detail && (
                  <Touchline
                    watch={viewing.watch}
                    detail={detail}
                    matchId={game.id}
                    record={record}
                    toggle={() => set(!record)}
                  />
                )}
                {played(game) && detail && <FinalStats game={game} teams={teams} />}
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
