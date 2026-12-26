package services.tactics.objects.apiTypes

import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}
import services.tactics.objects.RuleRef
import services.timeline.objects.ReadAt

final case class TriggerExample(at: ReadAt, scene: Option[Scene], matched: Vector[RuleRef])

object TriggerExample:
  given Encoder[TriggerExample] = deriveEncoder
  given Decoder[TriggerExample] = deriveDecoder
