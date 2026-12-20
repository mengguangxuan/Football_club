package services.timeline.objects.apiTypes

import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}
import services.career.objects.CareerId

final case class RevisionPage(worldId: CareerId, throughRevision: Long, entries: Vector[RevisionEntry], nextAfter: Option[Long])

object RevisionPage:
  given Encoder[RevisionPage] = deriveEncoder
  given Decoder[RevisionPage] = deriveDecoder
