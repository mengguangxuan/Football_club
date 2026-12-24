package services.matches.utils.grf.protocol

import services.tactics.objects.TeamInstructions
import io.circe.{Decoder, JsonObject}
import io.circe.generic.semiauto.deriveDecoder
import services.matches.objects.ManagerPhase

private[matches] final case class GrfResponse(
  status: GrfResponse.Status, build: String, events: Vector[GrfEvent], snapshot: Option[GrfSnapshot],
  report: Option[JsonObject], confirmedMs: Option[Int], frames: Vector[GrfResponse.Sample]
)

private[matches] object GrfResponse:
  enum Reason:
    case HalfTime, FullTime, Restart, TargetReached
  object Reason:
    given Decoder[Reason] = Decoder.decodeString.emap(name =>
      values.find(_.toString == name).toRight("Unknown GRF stop reason " + name))

  final case class Appearance(squadIndex: Int, entered: Int, left: Int, dismissed: Boolean,
    playedMs: Int, fitness: Double, cards: Int, goals: Option[Int], shots: Option[Int])
  object Appearance:
    given Decoder[Appearance] = deriveDecoder

  final case class Side(slots: Vector[Int], used: Int, shots: Int, ownGoalsFor: Int,
    uncreditedGoals: Int, players: Vector[Appearance], tactics: TeamInstructions,
    lanes: Vector[String], directives: io.circe.JsonObject)
  object Side:
    // Native acknowledgements must include even neutral inputs. Never fill missing values.
    private val fields = TeamInstructions.encoder.encodeObject(TeamInstructions.default).keys.toSet
    private given Decoder[TeamInstructions] = TeamInstructions.decoder
      .validate(_.keys.exists(_.toSet == fields), "Incomplete GRF tactics")
    given Decoder[Side] = deriveDecoder

  final case class Status(phase: ManagerPhase, reason: Reason, windowId: Int, matchTimeMs: Int,
    physicsTick: Int, score: Vector[Int], halfTime: Vector[Int], teams: Vector[Side], protocol: Int, restart: Int)
  object Status:
    given Decoder[Status] = deriveDecoder

  final case class PositionSample(id: Int, x: Double, y: Double)
  object PositionSample:
    given Decoder[PositionSample] = deriveDecoder

  final case class Sample(ms: Int, tick: Int, ball: Vector[Double], teams: Vector[Vector[PositionSample]])
  object Sample:
    given Decoder[Sample] = deriveDecoder

  given Decoder[GrfResponse] = deriveDecoder
