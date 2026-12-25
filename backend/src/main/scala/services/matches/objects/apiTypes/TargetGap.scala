package services.matches.objects.apiTypes

import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}
import services.tactics.objects.*
import services.athlete.objects.{AthleteId, Position}

enum TargetGap:
  case NotRegistered(player: AthleteId)
  case Substitute(player: AthleteId)
  case Withdrawn(player: AthleteId)
  case Dismissed(player: AthleteId)
  case Vacant(position: FormationPositionId)
  case AbsentKind(kind: Position)
  case KeeperExcluded(player: AthleteId)

object TargetGap:
  given Encoder[TargetGap] = deriveEncoder
  given Decoder[TargetGap] = deriveDecoder[TargetGap]
