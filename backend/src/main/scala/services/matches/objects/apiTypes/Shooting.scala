package services.matches.objects.apiTypes

import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}

// Blocked counts the shooter's attempts, blocks the defender's interventions.
// Woodwork can overlap any outcome, including a goal.
final case class Shooting(
  onTarget: Int,
  offTarget: Int,
  blocked: Int,
  unresolved: Int,
  woodwork: Int,
  blocks: Int,
  held: Int,
  parried: Int,
  insideBox: Int,
  multiDefender: Int,
  goalLineBlocks: Int
):
  def attempts: Long = onTarget.toLong + offTarget + blocked + unresolved
  def saves: Long = held.toLong + parried

object Shooting:
  given Encoder[Shooting] = deriveEncoder
  given Decoder[Shooting] = deriveDecoder[Shooting].emap { s =>
    Either.cond(s.onTarget >= 0 && s.offTarget >= 0 && s.blocked >= 0 && s.unresolved >= 0 &&
      s.woodwork >= 0 && s.woodwork <= s.attempts && s.blocks >= 0 && s.held >= 0 && s.parried >= 0 &&
      s.insideBox >= 0 && s.insideBox <= s.attempts && s.multiDefender >= 0 && s.multiDefender <= s.attempts &&
      s.goalLineBlocks >= 0 && s.goalLineBlocks <= s.blocks,
      s, "Inconsistent shooting totals")
  }

  private[matches] def sum(rows: Vector[Shooting]): Shooting =
    def total(field: Shooting => Int): Int = Math.toIntExact(rows.map(field(_).toLong).sum)
    Shooting(total(_.onTarget), total(_.offTarget), total(_.blocked), total(_.unresolved),
      total(_.woodwork), total(_.blocks), total(_.held), total(_.parried),
      total(_.insideBox), total(_.multiDefender), total(_.goalLineBlocks))
