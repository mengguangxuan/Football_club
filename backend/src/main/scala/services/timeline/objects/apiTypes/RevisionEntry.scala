package services.timeline.objects.apiTypes

import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}
import java.time.Instant
import services.career.objects.CareerEvent

final case class RevisionEntry(revision: Long, instant: Instant, events: Vector[CareerEvent])

object RevisionEntry:
  given Encoder[RevisionEntry] = deriveEncoder
  given Decoder[RevisionEntry] = deriveDecoder
