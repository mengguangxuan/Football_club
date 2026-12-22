package services.matches.objects.apiTypes

import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}

final case class PassLink[Player](
  passer: Player, receiver: Player, completed: Int
)

object PassLink:
  given [Player: Encoder]: Encoder[PassLink[Player]] = deriveEncoder
  given [Player: Decoder]: Decoder[PassLink[Player]] = deriveDecoder
