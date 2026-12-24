package services.matches.utils.grf.protocol

import io.circe.Encoder
import io.circe.generic.semiauto.deriveEncoder
import services.athlete.objects.{AthleteAttributes, AthleteId}
import services.tactics.objects.Tactic
import services.matches.utils.grf.protocol.GrfDirective.*

private[matches] final case class GrfDirectives(rules: Vector[Preference], limits: Vector[Limit])

private[matches] object GrfDirectives:
  given Encoder[GrfDirectives] = deriveEncoder

  def compile(tactic: Tactic, roster: Vector[AthleteId],
      frozen: Map[AthleteId, AthleteAttributes]): GrfDirectives =
    val source = tactic.directives.fold(msg => throw new IllegalArgumentException(msg), identity)
    val bind = new GrfBinding(tactic.formation, roster, frozen)
    val rules = source.rules.map(r =>
      Preference(bind.selector(r.target), bind.instruction(r.instruction), r.tendency, r.score))
    val limits = source.runLimits.map(l => Limit(bind.selector(l.group), l.kind, l.maximum))
    GrfDirectives(rules, limits)
