package services.tactics.objects.apiTypes

import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}
import services.tactics.objects.*
import services.athlete.objects.AthleteId
import cats.data.NonEmptyVector

enum TacticProblem:
  case DuplicateEntry(id: CoachTacticId, indices: NonEmptyVector[Int])
  case WrongSize(count: Int)
  case GoalkeeperCount(count: Int)
  case DuplicatePosition(id: FormationPositionId)
  case OutsidePitch(id: FormationPositionId)
  case ChangedPositionOrder
  case EmptyEntry(id: CoachTacticId)
  case BlankText(id: CoachTacticId)
  case TooManyDirectives(rules: Int, limits: Int)
  case UnknownPosition(at: TargetUse, id: FormationPositionId)
  case UnresolvedPlayers(requested: Vector[AthleteId])
  case ConflictingRules(first: RuleRef, second: RuleRef)
  case InvalidInstructions
  case InvalidVersion

object TacticProblem:
  given Encoder[TacticProblem] = deriveEncoder
  given Decoder[TacticProblem] = deriveDecoder[TacticProblem]
