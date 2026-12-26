package services.matches.objects.apiTypes

import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}
import services.tactics.objects.FormationPoint

final case class PracticeFrame(
    ms: Int, players: Vector[FormationPoint], opponents: Vector[FormationPoint],
    ball: FormationPoint, height: Double, owner: Int, holder: Int)

object PracticeFrame:
  given Encoder[PracticeFrame] = deriveEncoder
  given Decoder[PracticeFrame] = deriveDecoder
