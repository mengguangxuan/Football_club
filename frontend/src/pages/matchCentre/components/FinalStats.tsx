import type { Match } from '@/objects/matches/matchplay/Match'
import type { Team } from '@/objects/squad/team/Team'
import { useCareer } from '@/layouts/career'
import { QueryView, useQuery } from '@/system/api/useQuery'
import { loadReview } from '@/pages/matchAnalysis/functions/loadReview'
import { Comparison } from '@/pages/matchAnalysis/components/Comparison'

export function FinalStats({ game, teams }: { game: Match; teams: Team[] }) {
  const {
    at: { worldId, revision },
  } = useCareer()
  const query = useQuery(JSON.stringify([worldId, game.id, revision]), () =>
    loadReview(game, worldId, revision),
  )
  return (
    <section className="panel p-5">
      <QueryView query={query}>{(review) => <Comparison review={review} teams={teams} compact />}</QueryView>
    </section>
  )
}
