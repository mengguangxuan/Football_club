import type { Match } from '@/objects/matches/matchplay/Match'
import type { DetailedMatch } from '@/objects/matches/matchplay/DetailedMatch'
import type { MatchFrame } from '@/objects/matches/matchplay/field/MatchFrame'
import type { Team } from '@/objects/squad/team/Team'
import type { Review } from '@/pages/matchAnalysis/functions/readReport'
import { Timeline } from '@/ui/career/Timeline'
import { played } from '@/ui/career/matches'
import { withShots } from '../functions/shotReview'
import { FinalStats } from './FinalStats'
import { Replay } from './Replay'

export function MatchRecording({ game, detail, teams, cache }: {
  game: Match
  detail: DetailedMatch
  teams: Team[]
  cache: React.RefObject<{ id: string; revision: number; frames: MatchFrame[] } | null>
}) {
  function replay(review?: Review) {
    const data = review ? withShots(detail, review) : { detail, outcomes: undefined }
    return (
      <div className="grid gap-4 lg:grid-cols-[2fr_1fr]">
        <Replay key={game.id} game={game} {...data} cache={cache} />
        <Timeline detail={data.detail} teams={teams} />
      </div>
    )
  }
  return played(game) ? <FinalStats game={game} teams={teams}>{replay}</FinalStats> : replay()
}
