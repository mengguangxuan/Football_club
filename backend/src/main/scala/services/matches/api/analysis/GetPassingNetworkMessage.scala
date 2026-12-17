package services.matches.api

import cats.effect.IO
import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}
import java.sql.Connection
import services.career.objects.CareerId
import services.matches.objects.*
import services.matches.utils.RecordedMatch
import services.squad.objects.AthleteId
import services.matches.objects.apiTypes.PlayerDistribution
import services.matches.utils.Passing

final case class GetPassingNetworkMessage(worldId: CareerId, matchId: MatchId, athleteId: Option[AthleteId] = None) extends MatchQuery[Vector[PlayerDistribution]]:
  override protected def summaryOnly: Vector[PlayerDistribution] = Vector.empty

  private[matches] override def plan(connection: Connection, recording: RecordedMatch): IO[Vector[PlayerDistribution]] =
    for
      outcomes <- GetPassOutcomesMessage(worldId, matchId, athleteId).plan(connection, recording)
      players <- recording.appearances
    yield
      val passes = outcomes.groupBy(_.pass.fact.touch.by)
      players.filter(p => athleteId.forall(_ == p.athleteId)).map { player =>
        val attempts = passes.get(player.athleteId).orElse(Option.when(recording.allPasses)(Vector.empty))
        PlayerDistribution(player.athleteId, player.teamId, attempts.map(Passing.summary))
      }

object GetPassingNetworkMessage:
  given Encoder[GetPassingNetworkMessage] = deriveEncoder
  given Decoder[GetPassingNetworkMessage] = deriveDecoder
