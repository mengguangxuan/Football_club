package services.matches.utils.grf.protocol

import cats.data.NonEmptyVector
import io.circe.{Encoder, Json}
import io.circe.generic.semiauto.deriveEncoder
import io.circe.syntax.*
import services.tactics.objects.*

/** Snapshot-local indices are not domain IDs. A player keeps the same squad index after a switch. */
private[matches] object GrfDirective:
  opaque type SquadIndex = Int
  object SquadIndex:
    def at(index: Int): SquadIndex = index
    given Encoder[SquadIndex] = Encoder.encodeInt
  opaque type SlotIndex = Int
  object SlotIndex:
    def at(index: Int): SlotIndex = index
    given Encoder[SlotIndex] = Encoder.encodeInt

  enum Selector:
    case Everyone
    case Players(indices: Vector[SquadIndex])
    case Positions(indices: Vector[SlotIndex])
    case FormationPositions(indices: NonEmptyVector[SlotIndex])
  object Selector:
    given Encoder[Selector] = Encoder.instance { s =>
      val fields = Json.obj("kind" -> s.productPrefix.asJson)
      s match
        case Everyone => fields
        case Players(ids) => fields.mapObject(_.add("indices", ids.asJson))
        case Positions(ids) => fields.mapObject(_.add("indices", ids.asJson))
        case FormationPositions(ids) => fields.mapObject(_.add("indices", ids.asJson))
    }

  final case class Carrier(who: Selector, qualified: Option[Vector[SquadIndex]])
  object Carrier:
    given Encoder[Carrier] = deriveEncoder[Carrier].mapJson(_.dropNullValues)

  enum Decision:
    case WithBall(action: BallAction, phase: Option[AttackPhase])
    case Support(action: SupportAction, phase: Option[AttackPhase], self: OffBallFilter, carrier: Option[Carrier])
    case Defend(action: DefenceAction, when: DefenceWhen)
  object Decision:
    given Encoder[Decision] = Encoder.instance { d =>
      def branch(action: String, phase: Option[String], self: OffBallFilter = OffBallFilter(),
          carrier: Option[Carrier] = None): Json =
        val filter = Json.obj("within" -> self.within.asJson, "side" -> self.side.asJson).dropNullValues
        Json.obj("kind" -> d.productPrefix.asJson, "action" -> action.asJson, "phase" -> phase.asJson,
          "self" -> Option.when(self != OffBallFilter())(filter).asJson, "carrier" -> carrier.asJson).dropNullValues
      d match
        case WithBall(a, phase) => branch(a.toString, phase.map(_.toString))
        case Defend(a, w) => branch(a.toString, w.phase.map(_.toString), w.self)
        case Support(a, phase, filter, holder) =>
          val action = a match
            case SupportAction.StayWide => "StayWide"
            case SupportAction.Run(run) => run.toString
          branch(action, phase.map(_.toString), filter, holder)
    }

  final case class Preference(target: Selector, instruction: Decision, tendency: Tendency, score: Option[ScoreState])
  object Preference:
    given Encoder[Preference] = deriveEncoder[Preference].mapJson(_.dropNullValues)
  final case class Limit(group: Selector, kind: RunKind, maximum: PlayerCount)
  object Limit:
    given Encoder[Limit] = deriveEncoder
