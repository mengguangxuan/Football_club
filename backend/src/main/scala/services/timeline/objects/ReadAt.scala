package services.timeline.objects

import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}
import java.time.Instant
import services.career.objects.CareerId

final case class ReadAt(worldId: CareerId, revision: Long, instant: Instant)

object ReadAt:
  given Encoder[ReadAt] = deriveEncoder
  given Decoder[ReadAt] = deriveDecoder
