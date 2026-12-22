package services.matches.objects.apiTypes

import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}

// won/lost/unresolved refer to ground duels. Aerial first contacts are separate.
final case class Defense(
  tackles: Int,
  interceptions: Int,
  clearances: Int,
  won: Int,
  lost: Int,
  unresolved: Int,
  takeOnsWon: Int,
  dribbledPast: Int,
  aerialWon: Int,
  aerialLost: Int
):
  def duels: Long = won.toLong + lost + unresolved

object Defense:
  given Encoder[Defense] = deriveEncoder
  given Decoder[Defense] = deriveDecoder[Defense].emap { d =>
    Either.cond(d.tackles >= 0 && d.takeOnsWon >= 0 && d.tackles.toLong + d.takeOnsWon <= d.won && d.interceptions >= 0 &&
      d.clearances >= 0 && d.dribbledPast >= 0 && d.dribbledPast <= d.lost &&
      d.aerialWon >= 0 && d.aerialLost >= 0 && d.unresolved >= 0, d, "Inconsistent defense totals")
  }

  private[matches] def sum(rows: Vector[Defense]): Defense =
    def total(field: Defense => Int): Int = Math.toIntExact(rows.map(field(_).toLong).sum)
    Defense(total(_.tackles), total(_.interceptions), total(_.clearances),
      total(_.won), total(_.lost), total(_.unresolved), total(_.takeOnsWon), total(_.dribbledPast),
      total(_.aerialWon), total(_.aerialLost))
