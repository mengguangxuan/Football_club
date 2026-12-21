package services.matches.utils

import services.matches.objects.*
import services.matches.objects.apiTypes.*
import services.athlete.objects.AthleteId
import services.squad.objects.TeamId

// GRF exposes x / 54.4 and y / -83.6. The adapter maps those axes to a 0–100 display.
private[matches] object PitchAnalysis:
  def metres(dx: Double, dy: Double): Double = math.hypot(dx * 1.088, dy * 0.70224)
  def attack(point: PitchPoint, home: Boolean): PitchPoint =
    if home then point else PitchPoint(100 - point.x, 100 - point.y)
  def inBox(point: PitchPoint): Boolean =
    val x = (point.x - 50) * 1.088
    x >= 55 - 16.5 && x <= 55 && math.abs(point.y - 50) * 0.70224 <= 20.15

  private def resolve(values: Vector[Option[PassEnd]]): ZonePassing =
    ZonePassing(values.size, values.count(_.exists(_ != PassEnd.Interrupted)),
      values.count(_.exists(_.isInstanceOf[PassEnd.ReceivedBy])))

  def progress(outcomes: Vector[PassOutcome], receptions: Vector[LocatedReception], home: Boolean,
      close: Set[Timed[Pass]] = Set.empty): PassProgress =
    val zones = outcomes.flatMap(o => o.pass.fact.touch.at.map(p => (attack(p, home).x, o.end.map(_.fact))))
    def zone(test: Double => Boolean): ZonePassing =
      resolve(zones.filter(z => test(z._1)).map(_._2))
    val paths = receptions.flatMap(r => r.pass.fact.touch.at.map(p => attack(p, home) -> attack(r.at, home)))
    val entries = paths.collect { case (from, to) if !inBox(from) && inBox(to) => from }
    val wide = entries.count(p => math.abs(p.y - 50) * 0.70224 > 20.15)
    PassProgress(zone(_ < 100.0 / 3), zone(x => x >= 100.0 / 3 && x < 200.0 / 3), zone(_ >= 200.0 / 3),
      resolve(outcomes.filter(o => close(o.pass)).map(_.end.map(_.fact))),
      paths.size, paths.count((a, b) => b.x > a.x), paths.count((a, b) => (b.x - a.x) * 1.088 >= 10),
      wide, entries.size - wide)

private[matches] final class PitchAnalysis(fixture: Match, detail: DetailedMatch, frames: Vector[MatchFrame],
    outcomes: Vector[PassOutcome], reliable: Boolean, tracked: Boolean):
  private val contacts = BallContacts.verified(detail.events)
  private val shots = BallContacts.shots(detail.events)
  private val byStep = contacts.flatMap(t => t.engineStep.map(_ -> t)).groupMap(_._1)(_._2)
  private val samples = frames.flatMap(f => f.engineStep.map(_ -> f)).toMap
  private val readings = MatchSequence.readings(frames).flatMap(r => r.engineStep.map(_ -> r.fact)).toMap

  // Only use the actual controller. Never infer a reception from the intended target.
  def locate(step: Int, by: AthleteId): Option[PitchPoint] =
    byStep.getOrElse(step, Vector.empty).find(_.fact.by == by).flatMap(_.fact.at).orElse {
      (step to step + 2).iterator.takeWhile(s => readings.get(s).exists(r =>
        r.phase == PlayPhase.OpenPlay && r.control.controller.contains(by)))
        .flatMap(s => samples.get(s).map(_.ball.position)).nextOption()
    }

  private val receptions = outcomes.flatMap {
    case PassOutcome(pass, Some(Timed(_, PassEnd.ReceivedBy(by), Some(step)))) =>
      locate(step, by).map(LocatedReception(pass, by, _))
    case _ => None
  }

  private val teams = detail.plans.flatMap(p => p.lineup.starters.map(_.athleteId -> p.teamId)).toMap
  private val close = outcomes.map(_.pass).filter { pass =>
    val touch = pass.fact.touch
    (for
      point <- touch.at
      team <- teams.get(touch.by)
      frame <- pass.engineStep.flatMap(samples.get)
    yield frame.players.exists(p => teams.get(p.athleteId).exists(_ != team) &&
      PitchAnalysis.metres(p.point.x - point.x, p.point.y - point.y) <= 2)).contains(true)
  }.toSet

  def keeper(id: AthleteId, periods: Vector[TeamPossession]): Option[KeeperDistribution] =
    val keeperOnly = detail.plans.flatMap(plan => plan.lineup.starters.filter(_.athleteId == id)
      .map(entry => plan.tactic.formation.slots.exists(slot => slot.id == entry.slotId &&
        slot.position == services.athlete.objects.Position.Goalkeeper)))
    Option.when(keeperOnly.nonEmpty && keeperOnly.forall(identity) && reliable && detail.contactTrackingComplete.contains(true)) {
      val attempts = outcomes.filter(_.pass.fact.touch.by == id)
      val completed = attempts.filter(_.end.exists(_.fact.isInstanceOf[PassEnd.ReceivedBy]))
      val attacks = Option.when(tracked && detail.shotTrackingComplete.contains(true)) {
        periods.count { period =>
          teams.get(id).contains(period.teamId) && completed.exists { pass =>
            pass.pass.engineStep.exists(s => s >= period.startStep && s < period.endStep &&
              shots.exists(shot => teams.get(shot.fact.touch.by).contains(period.teamId) &&
                shot.engineStep.exists(t => t > s && t <= period.endStep)))
          }
        }
      }
      KeeperDistribution(attempts.size, completed.size, attacks)
    }

  def highPress(team: TeamId, changes: Vector[Turnover]): Option[HighPressSamples] =
    Option.when(tracked && detail.contactTrackingComplete.contains(true)) {
      def high(p: PitchPoint): Boolean = PitchAnalysis.attack(p, team == fixture.home).x >= 40
      val passes = outcomes.count(o => teams.get(o.pass.fact.touch.by).exists(_ != team) && o.pass.fact.touch.at.exists(high))
      val stops = changes.count(c => c.after.teamId == team && c.interception.flatMap(_.fact.at).exists(high))
      val fouls = detail.events.count(_.fact match
        case f: Foul => f.teamId == team && f.at.exists(high)
        case _ => false)
      HighPressSamples(passes, stops, fouls)
    }

  def field(team: TeamId, ids: Set[AthleteId]): Option[FieldStats] =
    Option.when(detail.contactTrackingComplete.contains(true)) {
      val home = team == fixture.home
      val own = contacts.filter(t => ids(t.fact.by))
      val attacking = own.flatMap(_.fact.at).map(PitchAnalysis.attack(_, home)).filter(_.x >= 200.0 / 3)
      val left = attacking.count(_.y < 100.0 / 3)
      val right = attacking.count(_.y >= 200.0 / 3)
      val locations = shots.filter(s => ids(s.fact.touch.by)).flatMap(_.fact.touch.at)
      val fouls = detail.events.collect { case Timed(_, f: Foul, _) => f }
      val cards = detail.events.collect { case Timed(_, CardShown(id, color), _) if ids(id) => color }
      val passes = Option.when(reliable)(PitchAnalysis.progress(outcomes.filter(o => ids(o.pass.fact.touch.by)),
        receptions.filter(r => ids(r.pass.fact.touch.by)), home, close))
      FieldStats(own.size, fouls.count(_.offender.exists(ids)), fouls.count(_.victim.exists(ids)),
        cards.count(_ == CardColor.Yellow), cards.count(_ == CardColor.Red),
        locations.count(p => PitchAnalysis.inBox(PitchAnalysis.attack(p, home))), locations.size,
        passes, left, attacking.size - left - right, right)
    }

  def regainPoints(team: TeamId): Option[Vector[PitchPoint]] = Option.when(tracked) {
    detail.events.collect { case Timed(_, Recovery(id, by), Some(step)) if team == id =>
      locate(step, by)
    }.flatten
  }

  // Count distinct preparations, not every step spent waiting at the flag.
  def corners(team: TeamId): Option[Int] = Option.when(tracked) {
    val starts = readings.iterator.collect {
      case (step, r) if r.phase == PlayPhase.Preparing(RestartKind.Corner) &&
          !readings.get(step - 1).exists(_.phase == r.phase) => step
    }
    starts.count { step =>
      Iterator.from(step).takeWhile(s => readings.get(s).exists(_.phase == PlayPhase.Preparing(RestartKind.Corner)))
        .flatMap(s => samples.get(s).map(_.ball.position)).find(p => math.abs(p.x - 50) > 45 &&
          math.abs(p.y - 50) > 40).exists(p => (p.x > 50) == (team == fixture.home))
    }
  }
