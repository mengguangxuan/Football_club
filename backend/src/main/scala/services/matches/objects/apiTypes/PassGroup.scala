package services.matches.objects.apiTypes

import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}

final case class PassGroup(
  attempts: Int, completed: Int, unresolved: Int
)

object PassGroup:
  given Encoder[PassGroup] = deriveEncoder
  given Decoder[PassGroup] = deriveDecoder[PassGroup].emap { v =>
    Either.cond(v.completed >= 0 && v.unresolved >= 0 && v.completed.toLong + v.unresolved <= v.attempts, v, "Inconsistent PassGroup")
  }
