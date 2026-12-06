// Adapted from Google Research Football (Copyright 2019 Google LLC & Bastiaan Konings).
// Licensed under Apache-2.0. See docs/licenses/google-research-football.md for sources and changes.
package services.football.utils

import services.football.objects.*
import services.football.utils.TacticalMovement.*

private[football] object CoachTactics:
  private[football] final case class Runner(at: PitchPoint, speed: Double)

  private[football] def mentality(instructions: TeamInstructions, goalsAhead: Int, minute: Int): Double =
    val base = instructions.mentality.getOrElse(Mentality.Balanced) match
      case Mentality.Cautious => -0.65
      case Mentality.Balanced => 0.0
      case Mentality.Attacking => 0.65
    // Use the upstream score/time adjustment within the coach's selected range.
    val scoreBias = (-goalsAhead * 0.5).max(-1.0).min(1.0)
    val timeFactor = 0.5 + 0.5 * minute / 90.0
    val adjustment = if instructions.adaptToScore.contains(true) then scoreBias * timeFactor * 0.55 else 0.0
    (base + adjustment).max(-1.0).min(1.0)

  private[football] def formationAnchor(base: PitchPoint, ball: PitchPoint, instructions: TeamInstructions,
    intent: Double, attacking: Boolean): PitchPoint =
    val coachWidth = instructions.width.getOrElse(TeamWidth.Standard) match
      case TeamWidth.Narrow => 0.78
      case TeamWidth.Standard => 1.0
      case TeamWidth.Wide => 1.17
    val width = coachWidth * (if attacking then 1.0 else 0.92)
    val drift = if attacking then 0.31 else 0.25
    val push = intent * (if attacking then 8.0 else 6.0)
    point(base.x + (ball.x - 50) * drift + push, 50 + (base.y - 50) * width + (ball.y - 50) * (1 - width * 0.82))

  private[football] def laneDanger(from: PitchPoint, to: PitchPoint, opponents: Vector[Runner], speed: Double): Double =
    val dx = to.x - from.x
    val dy = to.y - from.y
    val lengthSquared = dx * dx + dy * dy
    if lengthSquared == 0 then 0.0
    else
      val flight = math.sqrt(lengthSquared) / speed
      opponents.map { opponent =>
        val fraction = ((opponent.at.x - from.x) * dx + (opponent.at.y - from.y) * dy) / lengthSquared
        if fraction < 0 || fraction > 1.10 then 0.0
        else
          val along = fraction.min(1)
          val crossing = PitchPoint(from.x + dx * along, from.y + dy * along)
          val defenderTime = (distance(crossing, opponent.at) - 1.5).max(0) / opponent.speed
          val ballTime = 0.12 + flight * along
          (ballTime - defenderTime + 0.12).max(0).min(1)
      }.sum.min(1)

  private final case class Influence(at: PitchPoint, weight: Double, radius: Double)

  // Positive weights attract, negative weights repel. The radius gives local influences a linear falloff.
  private def movement(from: PitchPoint, length: Double, influences: Vector[Influence]): PitchPoint =
    val (dx, dy, total) = influences.foldLeft((0.0, 0.0, 0.0)) { case ((x, y, total), influence) =>
      val span = distance(from, influence.at)
      if span < 1e-6 then (x, y, total)
      else
        val weight = influence.weight * (1 - span / influence.radius).max(0)
        val scaled = if weight > 0 then weight * (span / 7).min(1) else weight
        (x + (influence.at.x - from.x) / span * scaled,
          y + (influence.at.y - from.y) / span * scaled, total + math.abs(weight))
    }
    if total == 0 then from else point(from.x + dx * length / total, from.y + dy * length / total)

  private[football] def supportTarget(anchor: PitchPoint, from: PitchPoint, ball: PitchPoint,
    teammates: Vector[PitchPoint], opponents: Vector[PitchPoint], passing: PassingStyle): PitchPoint =
    val supportWeight = passing match
      case PassingStyle.Short => 0.52
      case PassingStyle.Mixed => 0.36
      case PassingStyle.Direct => 0.18
    val separation = teammates.filter(p => distance(from, p) < 14).map(p => Influence(p, -0.4, 14))
    val passingShadows = opponents.filter(p => distance(from, p) < 12).map { opponent =>
      val gap = distance(ball, opponent).max(1)
      val behind = point(opponent.x + (opponent.x - ball.x) * 3 / gap, opponent.y + (opponent.y - ball.y) * 3 / gap)
      Influence(behind, -0.75, 11)
    }
    val anchorAndBall = Vector(Influence(anchor, 1.0, Double.PositiveInfinity),
      Influence(ball, supportWeight, 29), Influence(ball, -supportWeight * 2.4, 12))
    movement(from, 11, anchorAndBall ++ separation ++ passingShadows)

  private[football] def carryTarget(from: PitchPoint, goal: PitchPoint, opponents: Vector[PitchPoint],
    width: TeamWidth): PitchPoint =
    val pull = Vector(Influence(goal, 1.0, Double.PositiveInfinity))
    val pressure = opponents.filter(p => distance(from, p) < 14).map(p => Influence(p, -1.65, 14))
    val boundaryWeight = if width == TeamWidth.Wide then -0.55 else -0.9
    val touchlines = Vector(Influence(PitchPoint(from.x, 0), boundaryWeight, 10),
      Influence(PitchPoint(from.x, 100), boundaryWeight, 10),
      Influence(PitchPoint(100, from.y), -1.5, 7))
    movement(from, 8, pull ++ pressure ++ touchlines)
