package services.tactics.objects.apiTypes

import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}
import services.timeline.objects.ReadAt

final case class TacticHistoryPage(at: ReadAt, entries: Vector[TacticVersionInfo], nextBeforeVersion: Option[Int])

object TacticHistoryPage:
  given Encoder[TacticHistoryPage] = deriveEncoder
  given Decoder[TacticHistoryPage] = deriveDecoder
