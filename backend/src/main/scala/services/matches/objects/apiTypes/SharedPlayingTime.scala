package services.matches.objects.apiTypes

import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}

final case class SharedPlayingTime(sharedMs: Long, intervals: Vector[SharedInterval],
    knownGames: Int, missingGames: Int, outsideSquad: Int)

object SharedPlayingTime:
  given Encoder[SharedPlayingTime] = deriveEncoder
  given Decoder[SharedPlayingTime] = deriveDecoder
