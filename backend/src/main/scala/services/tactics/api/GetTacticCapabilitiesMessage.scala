package services.tactics.api

import cats.effect.IO
import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}
import java.sql.Connection
import services.athlete.objects.{Attribute, Position}
import services.career.objects.CareerError
import services.squad.api.GetRegisteredCoachMessage
import services.squad.objects.{CoachControl, TeamId}
import services.system.api.APIMessage
import services.tactics.objects.*
import services.tactics.objects.apiTypes.TacticCapabilities
import services.tactics.utils.TacticRules
import services.timeline.objects.ReadAt

final case class GetTacticCapabilitiesMessage(at: ReadAt, teamId: TeamId)
    extends APIMessage[Either[CareerError, TacticCapabilities]]:
  def plan(c: Connection): IO[Either[CareerError, TacticCapabilities]] =
    GetRegisteredCoachMessage(at, teamId, at.instant).plan(c).map(_.flatMap { coach =>
      Either.cond(coach.exists(_.control == CoachControl.Player),
        GetTacticCapabilitiesMessage.catalog, CareerError.InvalidState("The player does not manage this team"))
    })

object GetTacticCapabilitiesMessage:
  given Encoder[GetTacticCapabilitiesMessage] = deriveEncoder
  given Decoder[GetTacticCapabilitiesMessage] = deriveDecoder

  // Authoring contract. This endpoint does not launch or attest the installed GRF binary.
  private[tactics] val catalog = TacticCapabilities(1, BallAction.values.toVector,
    RunKind.values.toVector.map(SupportAction.Run.apply) :+ SupportAction.StayWide,
    DefenceAction.values.toVector, RunKind.values.toVector, Tendency.values.toVector,
    ScoreState.values.toVector, AttackPhase.values.toVector, DefencePhase.values.toVector,
    RelativeSide.values.toVector, Attribute.values.toVector, Position.values.toVector,
    TeamInstructions.default, Vector("phase"), Vector("phase", "self", "carrier"), Vector("phase", "self"),
    11, TacticRules.maxRules, TacticRules.maxLimits, .01f, 1f, engineVerified = false)
