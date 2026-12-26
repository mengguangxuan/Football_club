package services.tactics.api

import cats.effect.IO
import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}
import java.sql.Connection
import services.career.objects.CareerError
import services.squad.api.GetRegisteredCoachMessage
import services.squad.objects.{CoachControl, TeamId}
import services.system.api.APIMessage
import services.tactics.objects.apiTypes.TacticCapabilities
import services.tactics.utils.TacticCatalog
import services.timeline.objects.ReadAt

final case class GetTacticCapabilitiesMessage(at: ReadAt, teamId: TeamId)
    extends APIMessage[Either[CareerError, TacticCapabilities]]:
  def plan(c: Connection): IO[Either[CareerError, TacticCapabilities]] =
    GetRegisteredCoachMessage(at, teamId, at.instant).plan(c).map(_.flatMap { coach =>
      Either.cond(coach.exists(_.control == CoachControl.Player),
        TacticCatalog.capabilities, CareerError.InvalidState("The player does not manage this team"))
    })

object GetTacticCapabilitiesMessage:
  given Encoder[GetTacticCapabilitiesMessage] = deriveEncoder
  given Decoder[GetTacticCapabilitiesMessage] = deriveDecoder
