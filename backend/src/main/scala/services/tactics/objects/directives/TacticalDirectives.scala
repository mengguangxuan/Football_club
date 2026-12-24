package services.tactics.objects

import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}

/** A single immutable set of preferences and shared limits, independent of the GRF sliders. */
final case class TacticalDirectives private (
  rules: Vector[Rule],
  runLimits: Vector[RunLimit]
)

object TacticalDirectives:
  val empty: TacticalDirectives = new TacticalDirectives(Vector.empty, Vector.empty)

  def from(rules: Vector[Rule], runLimits: Vector[RunLimit]): Either[String, TacticalDirectives] =
    val unique = rules.distinct
    val keys = unique.distinctBy(rule => (rule.target, rule.instruction, rule.score))
    if unique.size != keys.size then Left("Conflicting tendencies for the same target, instruction and score")
    else
      val strictest = runLimits.groupMapReduce(limit => (limit.group, limit.kind))(identity) {
        (a, b) => if a.maximum.value <= b.maximum.value then a else b
      }
      val limits = runLimits.distinctBy(limit => (limit.group, limit.kind))
        .map(limit => strictest((limit.group, limit.kind)))
      Right(new TacticalDirectives(unique, limits))

  given Encoder[TacticalDirectives] = deriveEncoder
  given Decoder[TacticalDirectives] = deriveDecoder[TacticalDirectives]
    .validate(TacticDecoding.fields("rules", "runLimits"), "Unknown TacticalDirectives field")
    .emap(value => from(value.rules, value.runLimits))
