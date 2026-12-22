package services.matches.objects.apiTypes

import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}
import services.athlete.objects.AthleteId

/** None means unused. Some(0) is an entry confirmed at the final tick. */
final case class PlayingTime(athleteId: AthleteId, started: Boolean, durationMs: Option[Int]):
  def playedMs: Int = durationMs.getOrElse(0)

object PlayingTime:
  given Encoder[PlayingTime] = deriveEncoder
  given Decoder[PlayingTime] = deriveDecoder[PlayingTime].emap { p =>
    Either.cond(p.durationMs.forall(_ >= 0) && (!p.started || p.durationMs.isDefined), p, "Invalid playing time")
  }
