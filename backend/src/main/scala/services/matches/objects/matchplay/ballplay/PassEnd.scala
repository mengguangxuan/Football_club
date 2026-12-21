package services.matches.objects

import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}
import services.athlete.objects.AthleteId

enum PassEnd:
  case ReceivedBy(teammate: AthleteId)
  case OpponentControl(opponent: AthleteId)
  case ReturnedToPasser
  case OutOfPlay(restart: RestartKind)
  case Interrupted

object PassEnd:
  given Encoder[PassEnd] = deriveEncoder
  given Decoder[PassEnd] = deriveDecoder
