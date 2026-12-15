package services.matches.objects.apiTypes

import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}

final case class PlayerPassing(
  attempts: Int,
  completed: Int,
  opponentControl: Int,
  outOfPlay: Int,
  returnedToPasser: Int,
  unresolved: Int,
  connections: Vector[PassConnection]
)

object PlayerPassing:
  given Encoder[PlayerPassing] = deriveEncoder
  given Decoder[PlayerPassing] = deriveDecoder
