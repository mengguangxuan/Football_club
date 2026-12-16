package services.matches.utils

import scala.collection.mutable
import services.matches.objects.{DetailedMatch, Goal, GoalCredit, Match, MatchFrame, MatchSimulation, Recovery, Timed, TimelineFact}
import services.matches.objects.apiTypes.{MatchPlayerAnalysis, MatchReport, TeamAnalysis, TeamPossessionStats}
import services.squad.objects.{AthleteId, TeamId}

private[matches] object MatchAnalysis:
  private val columns = 10
  private val rows = 6

  def report(fixture: Match, detail: DetailedMatch, playback: Vector[MatchFrame]): MatchReport =
    val goals = counts(detail.events) { case Goal(team, Some(GoalCredit.ScoredBy(athlete))) => (team, athlete) }
    val shots = BallContacts.shots(detail.events).groupMapReduce(_.fact.touch.by)(_ => 1)(_ + _)
    val recoveries = counts(detail.events) { case Recovery(team, athlete) => (team, athlete) }
    val recordsAllShots = detail.shotTrackingComplete.contains(true) || (detail.simulation.isEmpty && shots.nonEmpty)
    val recordsRecoveries = detail.simulation.contains(MatchSimulation.Grf) || recoveries.nonEmpty
    val completePlayback = playback.iterator.map(frame => MatchParticipation.seconds(frame.clock))
      .sameElements((0 to MatchParticipation.seconds(detail.clock) by 5).iterator)
    val maps = heatmaps(if completePlayback || detail.frames.isEmpty then playback else detail.frames.distinctBy(_.clock.minute))
    val teams = detail.plans.flatMap(plan => plan.lineup.starters.map(_.athleteId -> plan.teamId)).toMap
    val reliableFrames = completePlayback && playback.forall(frame => frame.phase.isDefined && frame.control.isDefined)
    val events = if reliableFrames then detail.events else Vector.empty
    val outcomes = Passing.outcomes(events, playback, teams)
    val passes = outcomes.groupBy(_.pass.fact.touch.by)
    val tracked = reliableFrames && MatchSequence.complete(playback)
    val periods = if tracked then Possessions.periods(events, playback, teams) else Vector.empty
    val changes = Possessions.changes(periods, outcomes, events)
    val possession = if !tracked then Vector.empty else Vector(fixture.home, fixture.away).map { team =>
      val owned = periods.filter(_.teamId == team)
      TeamPossessionStats(team, owned.size, owned.map(p => p.endStep - p.startStep).sum,
        changes.count(_.before.teamId == team))
    }
    val allPasses = reliableFrames && detail.contactTrackingComplete.contains(true)
    val relations = DirectScoring.derive(events, playback, teams)
    val keys = relations.keyPasses.groupMapReduce(_.pass.fact.touch.by)(_ => 1)(_ + _)
    val assists = relations.assists.groupMapReduce(_.pass.fact.touch.by)(_ => 1)(_ + _)
    val complete = reliableFrames && detail.contactTrackingComplete.contains(true) && detail.shotTrackingComplete.contains(true)

    val pitch = new PitchAnalysis(fixture, detail, playback, outcomes, reliableFrames, tracked)
    val movement = new MovementAnalysis(detail, if completePlayback then playback else Vector.empty, tracked)
    val impacts = Option.when(tracked)(TurnoverEffects.derive(changes, events, teams, pitch.locate, playback))
    val goalsByTeam = detail.events.collect { case Timed(_, Goal(team, _), _) => team }
    val breakIndex = detail.events.indexWhere(_.fact == services.matches.objects.HalfTime)
    val summaries = Vector(fixture.home, fixture.away).map { team =>
      val home = team == fixture.home
      val ids = teams.collect { case (id, t) if t == team => id }.toSet
      val expected = if home then detail.score.homeGoals else detail.score.awayGoals
      val half = Option.when(breakIndex >= 0 && goalsByTeam.count(_ == team) == expected) {
        detail.events.take(breakIndex).count(_.fact match
          case Goal(t, _) => t == team
          case _ => false)
      }
      TeamAnalysis(team, half, pitch.field(team, ids), pitch.corners(team), pitch.highPress(team, changes), movement.line(home),
        pitch.regainPoints(team), impacts.map(_.filter(_.turnover.before.teamId == team)))
    }
    val players = Vector(fixture.home, fixture.away).flatMap { team =>
      val teamGoals = if team == fixture.home then detail.score.homeGoals else detail.score.awayGoals
      val allGoalsCredited = detail.events.count {
        case Timed(_, Goal(id, Some(_)), _) => id == team
        case _ => false
      } == teamGoals
      MatchParticipation.players(fixture.id, detail, team).filter(_.playedSeconds > 0).map { appearance =>
        val athlete = appearance.athleteId
        val player = (team, athlete)
        MatchPlayerAnalysis(athlete, team, appearance.playedSeconds, goals.getOrElse(player, 0),
          shots.get(athlete).orElse(Option.when(recordsAllShots)(0)),
          keys.get(athlete).orElse(Option.when(complete)(0)),
          assists.get(athlete).orElse(Option.when(complete && allGoalsCredited)(0)),
          passes.get(athlete).orElse(Option.when(allPasses)(Vector.empty)).map(Passing.summary),
          Option.when(recordsRecoveries)(recoveries.getOrElse(player, 0)),
          Option.when(tracked && allPasses)(changes.count(_.lostPass.exists(_.fact.touch.by == athlete))),
          Option.when(tracked && allPasses)(changes.count(_.interception.exists(_.fact.by == athlete))),
          maps.getOrElse(athlete, Vector.empty), pitch.field(team, Set(athlete)),
          movement.movement(athlete, team == fixture.home), pitch.keeper(athlete, periods),
          detail.participants.find(_.id == athlete).filter(_ => detail.simulation.contains(MatchSimulation.Grf) && detail.contactTrackingComplete.contains(true))
            .map(a => MatchFitness.after(a.condition.fitness, appearance.started)))
      }
    }

    MatchReport(players, possession, summaries)

  private def counts(events: Vector[Timed[TimelineFact]])(
    actor: PartialFunction[TimelineFact, (TeamId, AthleteId)]
  ): Map[(TeamId, AthleteId), Int] =
    events.iterator.map(_.fact).collect(actor).toVector.groupMapReduce(identity)(_ => 1)(_ + _)

  private def heatmaps(frames: Vector[MatchFrame]): Map[AthleteId, Vector[Vector[Int]]] =
    def cell(coordinate: Double, size: Int): Int =
      (coordinate * size / 100).toInt.max(0).min(size - 1)

    val grids = mutable.Map.empty[AthleteId, Array[Array[Int]]]
    frames.iterator.flatMap(_.players).foreach { player =>
      val grid = grids.getOrElseUpdate(player.athleteId, Array.ofDim[Int](rows, columns))
      grid(cell(player.point.y, rows))(cell(player.point.x, columns)) += 1
    }
    grids.iterator.map { (athlete, grid) => athlete -> grid.iterator.map(_.toVector).toVector }.toMap
