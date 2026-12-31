package services.matches.objects.apiTypes

import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}
import services.matches.objects.MatchClock

/** An active interval ends at the observed clock until the next confirmed change or full time. */
final case class PlanInterval(tactic: TacticVersionRef, from: MatchClock, until: MatchClock, active: Boolean)

object PlanInterval:
  given Encoder[PlanInterval] = deriveEncoder
  given Decoder[PlanInterval] = deriveDecoder
