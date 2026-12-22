package services.matches.objects.apiTypes

import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}

final case class Passing(
  touches: Int,
  attempts: Int,
  completed: Int,
  failed: Int,
  unresolved: Int,
  keyPasses: Int,
  assists: Int,
  forward: Int,
  progressive: Int,
  finalThirdEntries: Int,
  boxEntries: Int
)

object Passing:
  given Encoder[Passing] = deriveEncoder
  given Decoder[Passing] = deriveDecoder[Passing].emap { p =>
    Either.cond(p.touches >= p.attempts && p.attempts == p.completed.toLong + p.failed + p.unresolved &&
      p.failed >= 0 && p.unresolved >= 0 && p.completed >= p.keyPasses && p.keyPasses >= p.assists &&
      p.assists >= 0 && p.progressive >= 0 && p.progressive <= p.forward && p.forward <= p.completed &&
      p.finalThirdEntries >= 0 && p.finalThirdEntries <= p.forward &&
      p.boxEntries >= 0 && p.boxEntries <= p.completed, p, "Inconsistent passing totals")
  }
