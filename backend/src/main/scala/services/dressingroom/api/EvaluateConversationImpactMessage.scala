package services.dressingroom.api

import cats.effect.IO
import java.sql.Connection
import services.dressingroom.objects.PlayerRequest
import services.dressingroom.objects.RequestStatus.*
import services.system.api.APIMessage

/** Only a verified transition may change a player's opinion of the coach. */
final case class EvaluateConversationImpactMessage(before: PlayerRequest, after: PlayerRequest, current: Int)
    extends APIMessage[Int]:
  def plan(c: Connection): IO[Int] = IO.delay {
    val adjustment = (before.status, after.status) match
      case (Waiting, Waiting) if before.missed.size == 5 && after.missed.size == 6 &&
          after.missed.startsWith(before.missed) && after.missed.distinct.size == 6 => -10
      case (Waiting, Explained) => 5
      case (Waiting, Declined) => -5
      case (Promised, Fulfilled) if after.bestMs >= 1800000 => 10
      case (Promised, Broken) if after.checked.distinct.size == 2 && after.bestMs < 1800000 => -15
      case _ => 0
    val same = before.id == after.id && before.coach == after.coach && before.athleteId == after.athleteId
    if same then (current + adjustment).max(-100).min(100) - current else 0
  }
