package services.matches.utils

import scala.collection.mutable
import services.matches.objects.{DetailedMatch, Match, MatchAction, MatchClock, MatchEvent, MatchFrame, MatchSimulation}
import services.matches.objects.apiTypes.MatchPlayerAnalysis
import services.squad.objects.{AthleteId, TeamId}

private[matches] object MatchAnalysis:
  private val columns = 10
  private val rows = 6

  private[matches] def players(fixture: Match, detail: DetailedMatch, playback: Vector[MatchFrame]): Vector[MatchPlayerAnalysis] =
    val goals = counts(detail.events) { case MatchAction.Goal(team, Some(athlete)) => (team, athlete) }
    val shots = counts(detail.events) { case MatchAction.Shot(team, athlete, _) => (team, athlete) }
    val recoveries = counts(detail.events) { case MatchAction.Recovery(team, athlete) => (team, athlete) }
    val recordsAllShots = detail.shotTrackingComplete.contains(true) || (detail.simulation.isEmpty && shots.nonEmpty)
    val recordsRecoveries = detail.simulation.contains(MatchSimulation.Grf) || recoveries.nonEmpty
    val maps = heatmaps(heatmapFrames(detail, playback))

    Vector(fixture.home, fixture.away).flatMap { team =>
      timePlayed(detail, team).map { (athlete, duration) =>
        val player = (team, athlete)
        MatchPlayerAnalysis(athlete, team, duration, goals.getOrElse(player, 0),
          shots.get(player).orElse(Option.when(recordsAllShots)(0)),
          Option.when(recordsRecoveries)(recoveries.getOrElse(player, 0)),
          maps.getOrElse(athlete, Vector.empty))
      }
    }

  private def counts(events: Vector[MatchEvent])(
    actor: PartialFunction[MatchAction, (TeamId, AthleteId)]
  ): Map[(TeamId, AthleteId), Int] =
    events.iterator.map(_.action).collect(actor).toVector.groupMapReduce(identity)(_ => 1)(_ + _)

  private def seconds(clock: MatchClock): Int = clock.minute * 60 + clock.second.getOrElse(0)

  private def timePlayed(detail: DetailedMatch, team: TeamId): Vector[(AthleteId, Int)] =
    val plans = detail.plans.filter(_.teamId == team)
    val ends = plans.drop(1).map(plan => seconds(plan.effectiveAt)) :+ seconds(detail.clock)
    val intervals = plans.zip(ends).flatMap { (plan, end) =>
      val duration = (end - seconds(plan.effectiveAt)).max(0)
      plan.lineup.starters.map(_.athleteId -> duration)
    }
    val totals = intervals.groupMapReduce(_._1)(_._2)(_ + _)
    intervals.map(_._1).distinct.map(athlete => athlete -> totals(athlete))

  private def heatmapFrames(detail: DetailedMatch, playback: Vector[MatchFrame]): Vector[MatchFrame] =
    val complete = playback.iterator.map(frame => seconds(frame.clock))
      .sameElements((0 to seconds(detail.clock) by 5).iterator)
    if complete || detail.frames.isEmpty then playback
    else detail.frames.distinctBy(_.clock.minute)

  private def heatmaps(frames: Vector[MatchFrame]): Map[AthleteId, Vector[Vector[Int]]] =
    def cell(coordinate: Double, size: Int): Int =
      (coordinate * size / 100).toInt.max(0).min(size - 1)

    val grids = mutable.Map.empty[AthleteId, Array[Array[Int]]]
    frames.iterator.flatMap(_.players).foreach { player =>
      val grid = grids.getOrElseUpdate(player.athleteId, Array.ofDim[Int](rows, columns))
      grid(cell(player.point.y, rows))(cell(player.point.x, columns)) += 1
    }
    grids.iterator.map { (athlete, grid) => athlete -> grid.iterator.map(_.toVector).toVector }.toMap
