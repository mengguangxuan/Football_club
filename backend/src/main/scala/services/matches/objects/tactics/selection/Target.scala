package services.matches.objects

import cats.data.NonEmptySet
import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}
import services.athlete.objects.{AthleteId, Position}

/** Membership is resolved against the selected team's current lineup. */
enum Target:
  case Everyone
  case Players(ids: NonEmptySet[AthleteId])
  case FormationPositions(ids: NonEmptySet[FormationPositionId])
  case Positions(kinds: NonEmptySet[Position])

object Target:
  given Encoder[Target] = deriveEncoder
  given Decoder[Target] = deriveDecoder[Target]
    .validate(TacticDecoding.branch(
      "Everyone" -> Set.empty, "Players" -> Set("ids"),
      "FormationPositions" -> Set("ids"), "Positions" -> Set("kinds")
    ), "Expected one known selection target")
    .ensure({
      case Players(ids) => ids.toSortedSet.forall(_.value.trim.nonEmpty)
      case _ => true
    }, "Player IDs must not be blank")
