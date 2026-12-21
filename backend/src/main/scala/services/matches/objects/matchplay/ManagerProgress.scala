package services.matches.objects

import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}
import services.athlete.objects.AthleteId

/** Only confirmed information and the coach's editable drafts. Engine bytes stay private. */
final case class ManagerProgress(
  phase: ManagerPhase,
  matchTimeMs: Int,
  physicsTick: Int,
  windowId: Option[Int],
  build: Option[String],
  nextEvent: Int,
  players: Vector[Player],
  dismissed: Set[AthleteId],
  pending: Vector[MatchPlan],
  restart: Option[RestartKind] = None
)

object ManagerProgress:
  val initial = ManagerProgress(ManagerPhase.PreMatch, 0, 0, None, None, 0, Vector.empty, Set.empty, Vector.empty)
  given Encoder[ManagerProgress] = deriveEncoder
  given Decoder[ManagerProgress] = deriveDecoder
