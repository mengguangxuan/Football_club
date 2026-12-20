package services.matches.api

import cats.data.EitherT
import cats.effect.IO
import io.circe.{Decoder, Encoder, Json}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}
import io.circe.syntax.*
import java.sql.Connection
import services.career.objects.{CareerError, CareerEvent, CareerState}
import services.matches.objects.{MatchId, MatchResult, MatchState}
import services.career.objects.apiTypes.{CareerChange, WorldUpdate, WorldWrite}
import services.squad.api.GetSquadAtMessage
import services.squad.objects.apiTypes.SquadAt
import services.matches.utils.FixtureRules
import services.career.tables.WorldFrameTable.WorldFrameTable
import services.system.api.APIMessage

final case class ResolveMatchSummaryMessage(
  write: WorldWrite,
  matchId: MatchId
) extends APIMessage[Either[CareerError, WorldUpdate]]:
  override def plan(connection: Connection): IO[Either[CareerError, WorldUpdate]] =
    val request = Json.obj(getClass.getSimpleName -> this.asJson)
    WorldFrameTable.writeSteps(connection, write, request) { state =>
      (for
        fixture <- EitherT.fromEither[IO](FixtureRules.ready(state, matchId))
        homeRoster <- EitherT.liftF(GetSquadAtMessage(state, fixture.home, state.at).plan(connection))
        awayRoster <- EitherT.liftF(GetSquadAtMessage(state, fixture.away, state.at).plan(connection))
      yield
        val result = simulateScore(state, homeRoster, awayRoster)
        val next = FixtureRules.replace(state, fixture.copy(state = MatchState.Finished(result, None)))
        Vector(CareerChange(next, Vector(CareerEvent.MatchFinished(matchId))))
      ).value
    }

  private def simulateScore(state: CareerState, homeRoster: SquadAt, awayRoster: SquadAt): MatchResult =
    val random = new scala.util.Random(state.seed ^ matchId.value.hashCode.toLong)
    def strength(roster: SquadAt): Double =
      val squad = state.athletes.filter(a => roster.available.contains(a.id))
      val attack = squad.map(a => (100.0 * (a.attributes.technicalShot + a.attributes.technicalShortPass) + a.condition.fitness) / 3.0)
        .sorted(Ordering.Double.TotalOrdering.reverse).take(11)
      attack.sum / 11
    def goals(own: Double, other: Double): Int =
      val probability = (0.22 + (own - other) / 180).max(0.05).min(0.65)
      (1 to 6).count(_ => random.nextDouble() < probability)
    val (homeStrength, awayStrength) = (strength(homeRoster), strength(awayRoster))
    MatchResult(goals(homeStrength, awayStrength), goals(awayStrength, homeStrength))

object ResolveMatchSummaryMessage:
  given Encoder[ResolveMatchSummaryMessage] = deriveEncoder
  given Decoder[ResolveMatchSummaryMessage] = deriveDecoder
