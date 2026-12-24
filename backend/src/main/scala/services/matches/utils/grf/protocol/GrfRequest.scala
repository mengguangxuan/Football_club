package services.matches.utils.grf.protocol

import services.tactics.objects.TeamInstructions
import io.circe.Encoder
import io.circe.generic.semiauto.deriveEncoder
import services.athlete.objects.{AthleteAttributes, AthleteId}
import services.career.objects.CareerId
import services.matches.objects.MatchId
import services.squad.objects.TeamId

private[matches] final case class GrfRequest(
  start: GrfRequest.Start, snapshot: Option[GrfSnapshot], targetMs: Int, sampleMs: Int,
  stopAtRestart: Boolean, changes: Vector[GrfRequest.Change], windowId: Option[Int],
  expectedBefore: Option[Vector[GrfRequest.Expected]]
)

private[matches] object GrfRequest:
  val protocolVersion = 15

  enum Role:
    case GK, LB, CB, RB, DM, CM, AM, LM, RM, CF
  object Role:
    given Encoder[Role] = Encoder.encodeString.contramap(_.toString)

  final case class Slot(x: Double, y: Double, role: Role, referenceX: Double, lane: String)
  object Slot:
    given Encoder[Slot] = deriveEncoder

  final case class Team(team: TeamId, roster: Vector[AthleteId], formation: Vector[Slot],
      tactics: TeamInstructions, squad: Vector[AthleteAttributes], directives: GrfDirectives)
  object Team:
    given Encoder[Team] = deriveEncoder

  final case class Start(protocol: Int, world: CareerId, `match`: MatchId, seed: Int,
      teams: Vector[Team], statistics: Boolean)
  object Start:
    given Encoder[Start] = deriveEncoder

  final case class Expected(slots: Vector[Int], tactics: TeamInstructions,
    lanes: Vector[String], directives: GrfDirectives)
  object Expected:
    given Encoder[Expected] = deriveEncoder

  // Python branches on key presence. Absent changes and windows must be omitted.
  final case class Change(side: Int, slots: Vector[Int], formation: Option[Vector[Slot]],
      tactics: Option[TeamInstructions], directives: Option[GrfDirectives])
  object Change:
    given Encoder[Change] = deriveEncoder[Change].mapJson(_.dropNullValues)

  given Encoder[GrfRequest] = deriveEncoder[GrfRequest].mapJson(_.dropNullValues)
