package services.tactics.objects

import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}

final case class Tactic(
  id: TacticId,
  version: Int,
  formation: Formation,
  instructions: TeamInstructions,
  entries: Vector[CoachTactic] = Vector.empty
):
  def directives: Either[String, TacticalDirectives] =
    TacticalDirectives.from(entries.flatMap(_.rules), entries.flatMap(_.runLimits))

  def sourcesOf(rule: Rule): Vector[RuleRef] =
    entries.flatMap(entry => entry.rules.zipWithIndex.collect {
      case (candidate, i) if candidate == rule => RuleRef(entry.id, i)
    })

  // Include looser caps so removing the strictest entry can restore the next one.
  def sourcesOf(limit: RunLimit): Vector[LimitRef] =
    entries.flatMap(entry => entry.runLimits.zipWithIndex.collect {
      case (candidate, i) if candidate.kind == limit.kind && candidate.group == limit.group =>
        LimitRef(entry.id, i)
    })

object Tactic:
  given Encoder[Tactic] = deriveEncoder
  given Decoder[Tactic] = deriveDecoder[Tactic]
    .prepare(_.withFocus(_.mapObject(obj =>
      if obj.contains("entries") then obj else obj.add("entries", io.circe.Json.arr()))))
    .validate(TacticDecoding.fields("id", "version", "formation", "instructions", "entries"),
      "Unsupported Tactic fields. Use the current GRF tactic format.")
