import type { DetailedMatch } from '@/objects/matches/matchplay/DetailedMatch'
import { GetMatchPlaybackApi } from '@/apis/matches/GetMatchPlaybackApi'
import type { Match } from '@/objects/matches/matchplay/Match'
import type { MatchFrame } from '@/objects/matches/matchplay/field/MatchFrame'
import { useCareer } from '@/layouts/career'
import { QueryView, useQuery } from '@/system/api/useQuery'
import { Playback } from './Playback'

export function Replay({
  game,
  detail,
  outcomes,
  cache,
}: {
  game: Match
  detail: DetailedMatch
  outcomes?: Map<string, string>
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
        {(frames) => <Playback outcomes={outcomes} frames={frames} home={game.home} detail={detail} />}
      </QueryView>
    </div>
  )
}
