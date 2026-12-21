package services.matches.utils

import services.matches.objects.apiTypes.*
import services.athlete.objects.AthleteId
import services.squad.objects.TeamId
import services.matches.objects.*

/** Immutable inputs and demand-driven indexes. One instance per query, never shared across saves. */
private[matches] final class RecordedMatch(fixture: Match, detail: DetailedMatch, playback: Vector[MatchFrame]):
  private val sides = Vector(fixture.home, fixture.away)
  private val teams = detail.plans.flatMap(plan => plan.lineup.starters.map(_.athleteId -> plan.teamId)).toMap
  private val completePlayback = playback.iterator.map(frame => MatchParticipation.seconds(frame.clock))
    .sameElements((0 to MatchParticipation.seconds(detail.clock) by 5).iterator)
  private val reliable = completePlayback && playback.forall(frame => frame.phase.isDefined && frame.control.isDefined)
  private val events = if reliable then detail.events else Vector.empty
  private val allPasses = reliable && detail.contactTrackingComplete.contains(true)
  private lazy val tracked = reliable && MatchSequence.complete(playback)

  private lazy val outcomes = Passing.outcomes(events, playback, teams)
  private lazy val periods = if tracked then Possessions.periods(events, playback, teams) else Vector.empty
  private lazy val changes = Possessions.changes(periods, outcomes, events)
  private lazy val movement = new MovementAnalysis(detail, if completePlayback then playback else Vector.empty, tracked)
  private lazy val pitch = new PitchAnalysis(fixture, detail, playback, outcomes, reliable, tracked)

  def report(players: Vector[Player]): MatchReport =
    val summaries = teamStats
    val possession = summaries.flatMap { team =>
      team.losses.map { losses =>
        val owned = periods.filter(_.teamId == team.teamId)
        TeamPossessionStats(team.teamId, owned.size, owned.map(p => p.endStep - p.startStep).sum, losses.size)
      }
    }
    MatchReport(playerStats(players), possession, summaries)

  private def teamStats: Vector[TeamAnalysis] =
    val impacts = Option.when(tracked) {
      TurnoverEffects.derive(changes, events, teams, pitch.locate, playback)
    }
    val goalsByTeam = detail.events.collect { case Timed(_, Goal(team, _), _) => team }
    val breakIndex = detail.events.indexWhere(_.fact == HalfTime)
    sides.map { team =>
      val home = team == fixture.home
      val ids = teams.collect { case (id, t) if t == team => id }.toSet
      val expected = if home then detail.score.homeGoals else detail.score.awayGoals
      val half = Option.when(breakIndex >= 0 && goalsByTeam.count(_ == team) == expected) {
        detail.events.take(breakIndex).count(_.fact match
          case Goal(t, _) => t == team
          case _ => false)
      }
      TeamAnalysis(team, half, pitch.field(team, ids), pitch.corners(team),
        pitch.highPress(team, changes), movement.line(home),
        pitch.regainPoints(team), impacts.map(_.filter(_.turnover.before.teamId == team)))
    }

  private def playerStats(players: Vector[Player]): Vector[MatchPlayerAnalysis] =
    val frames = if completePlayback || detail.frames.isEmpty then playback else detail.frames.distinctBy(_.clock.minute)
    val maps = PlayerHeatmaps.build(frames)
    val passes = outcomes.groupBy(_.pass.fact.touch.by)
    val (keys, assists) = DirectScoring.counts(events, playback, teams)
    val goals = counts(detail.events) { case Goal(team, Some(GoalCredit.ScoredBy(athlete))) => (team, athlete) }
    val shots = BallContacts.shots(detail.events).groupMapReduce(_.fact.touch.by)(_ => 1)(_ + _)
    val recoveries = counts(detail.events) { case Recovery(team, athlete) => (team, athlete) }
    val recordsAllShots = detail.shotTrackingComplete.contains(true) || (detail.simulation.isEmpty && shots.nonEmpty)
    val recordsRecoveries = detail.simulation.contains(MatchSimulation.Grf) || recoveries.nonEmpty
    val complete = allPasses && detail.shotTrackingComplete.contains(true)
    sides.flatMap { team =>
      val teamGoals = if team == fixture.home then detail.score.homeGoals else detail.score.awayGoals
      val allGoalsCredited = detail.events.count {
        case Timed(_, Goal(id, Some(_)), _) => id == team
        case _ => false
      } == teamGoals
      players.filter(p => p.teamId == team).map { appearance =>
        val athlete = appearance.athleteId
        val attempts = passes.get(athlete).orElse(Option.when(allPasses)(Vector.empty))
        val player = (team, athlete)
        MatchPlayerAnalysis(athlete, team, appearance.playedSeconds, goals.getOrElse(player, 0),
          shots.get(athlete).orElse(Option.when(recordsAllShots)(0)),
          keys.get(athlete).orElse(Option.when(complete)(0)),
          assists.get(athlete).orElse(Option.when(complete && allGoalsCredited)(0)),
          attempts.map(Passing.summary),
          Option.when(recordsRecoveries)(recoveries.getOrElse(player, 0)),
          Option.when(tracked && allPasses)(changes.count(_.lostPass.exists(_.fact.touch.by == athlete))),
          Option.when(tracked && allPasses)(changes.count(_.interception.exists(_.fact.by == athlete))),
          maps.getOrElse(athlete, Vector.empty), pitch.field(team, Set(athlete)),
          movement.movement(athlete, team == fixture.home), pitch.keeper(athlete, periods),
          detail.participants.find(_.id == athlete).filter(_ => detail.simulation.contains(MatchSimulation.Grf) && detail.contactTrackingComplete.contains(true))
            .map(a => MatchFitness.after(a.condition.fitness, appearance.started)))
      }
    }

  private def counts(events: Vector[Timed[TimelineFact]])(
    actor: PartialFunction[TimelineFact, (TeamId, AthleteId)]
  ): Map[(TeamId, AthleteId), Int] =
    events.iterator.map(_.fact).collect(actor).toVector.groupMapReduce(identity)(_ => 1)(_ + _)
