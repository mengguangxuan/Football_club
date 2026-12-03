package services.football.api

import cats.effect.IO
import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}
import java.sql.Connection
import services.football.objects.*
import services.football.objects.apiTypes.CoachCommitmentView
import services.football.utils.WorldRules
import services.system.api.APIMessage

final case class GetCoachCommitmentsMessage(worldId: WorldId, teamId: TeamId, revision: Option[Long])
    extends APIMessage[Either[WorldError, Vector[CoachCommitmentView]]]:
  override def plan(connection: Connection): IO[Either[WorldError, Vector[CoachCommitmentView]]] =
    GetWorldMessage(worldId, revision).plan(connection).map(_.flatMap { frame =>
      Either.cond(frame.state.teams.exists(_.id == teamId), WorldRules.commitments(frame.state, teamId),
        WorldError.Missing("Team not found"))
    })

object GetCoachCommitmentsMessage:
  given Encoder[GetCoachCommitmentsMessage] = deriveEncoder
  given Decoder[GetCoachCommitmentsMessage] = deriveDecoder
