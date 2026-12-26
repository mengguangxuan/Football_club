package services.tactics.objects.apiTypes

import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}
import services.athlete.objects.AthleteId

/** A matched instruction can still lack a useful illustrative route. */
enum DropDeepHold:
  case Transition(player: AthleteId)
  case TooDeep(player: AthleteId)
  case NoSpace(player: AthleteId)

object DropDeepHold:
  given Encoder[DropDeepHold] = deriveEncoder
  given Decoder[DropDeepHold] = deriveDecoder
