package services.matches.api

import cats.effect.IO
import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}
import java.sql.Connection
import services.career.objects.CareerId
import services.matches.objects.*
import services.matches.utils.RecordedMatch
import services.matches.objects.apiTypes.MatchPlayerAnalysis
import services.matches.utils.{BallContacts, MatchFitness}
import services.squad.objects.{AthleteId, TeamId}

final case class GetPlayerMatchStatsMessage(worldId: CareerId, matchId: MatchId, athleteId: Option[AthleteId] = None) extends MatchQuery[Vector[MatchPlayerAnalysis]]:
  override protected def fromReport(report: services.matches.objects.apiTypes.MatchReport) = Some(report.players.filter(p => athleteId.forall(_ == p.athleteId)))
  override protected def summaryOnly: Vector[MatchPlayerAnalysis] = Vector.empty

  private[matches] override def plan(connection: Connection, recording: RecordedMatch): IO[Vector[MatchPlayerAnalysis]] =
    val detail = recording.detail
    val fixture = recording.fixture
    for
      relations <- GetScoringRelationsMessage(worldId, matchId).plan(connection, recording)
      network <- GetPassingNetworkMessage(worldId, matchId, athleteId).plan(connection, recording)
      periods <- GetPossessionsMessage(worldId, matchId).plan(connection, recording)
      movement <- GetPlayerMovementMessage(worldId, matchId, athleteId).plan(connection, recording)
      players <- recording.appearances
    yield
      val tracks = movement.map(t => t.athleteId -> t).toMap
      val passing = network.map(p => p.athleteId -> p.passing).toMap
      val goals = counts(detail.events) { case Goal(team, Some(GoalCredit.ScoredBy(athlete))) => (team, athlete) }
      val shots = BallContacts.shots(detail.events).groupMapReduce(_.fact.touch.by)(_ => 1)(_ + _)
      val recoveries = counts(detail.events) { case Recovery(team, athlete) => (team, athlete) }
      val recordsAllShots = detail.shotTrackingComplete.contains(true) || (detail.simulation.isEmpty && shots.nonEmpty)
      val recordsRecoveries = detail.simulation.contains(MatchSimulation.Grf) || recoveries.nonEmpty
      val keys = relations.keyPasses.groupMapReduce(_.pass.fact.touch.by)(_ => 1)(_ + _)
      val assists = relations.assists.groupMapReduce(_.pass.fact.touch.by)(_ => 1)(_ + _)
      val complete = recording.allPasses && detail.shotTrackingComplete.contains(true)
      recording.sides.flatMap { team =>
        val teamGoals = if team == fixture.home then detail.score.homeGoals else detail.score.awayGoals
        val allGoalsCredited = detail.events.count {
          case Timed(_, Goal(id, Some(_)), _) => id == team
          case _ => false
        } == teamGoals
        players.filter(p => p.teamId == team && athleteId.forall(_ == p.athleteId)).map { appearance =>
          val athlete = appearance.athleteId
          val track = tracks(athlete)
          val player = (team, athlete)
          MatchPlayerAnalysis(athlete, team, appearance.playedSeconds, goals.getOrElse(player, 0),
            shots.get(athlete).orElse(Option.when(recordsAllShots)(0)),
            keys.get(athlete).orElse(Option.when(complete)(0)),
            assists.get(athlete).orElse(Option.when(complete && allGoalsCredited)(0)),
            passing(athlete),
            Option.when(recordsRecoveries)(recoveries.getOrElse(player, 0)),
            Option.when(recording.tracked && recording.allPasses)(recording.changes.count(_.lostPass.exists(_.fact.touch.by == athlete))),
            Option.when(recording.tracked && recording.allPasses)(recording.changes.count(_.interception.exists(_.fact.by == athlete))),
            track.heatmap, recording.pitch.field(team, Set(athlete)),
            track.movement, recording.pitch.keeper(athlete, periods),
            detail.participants.find(_.id == athlete).filter(_ => detail.simulation.contains(MatchSimulation.Grf) && detail.contactTrackingComplete.contains(true))
              .map(a => MatchFitness.after(a.condition.fitness, appearance.started)))
        }
      }

  private def counts(events: Vector[Timed[TimelineFact]])(
    actor: PartialFunction[TimelineFact, (TeamId, AthleteId)]
  ): Map[(TeamId, AthleteId), Int] =
    events.iterator.map(_.fact).collect(actor).toVector.groupMapReduce(identity)(_ => 1)(_ + _)

object GetPlayerMatchStatsMessage:
  given Encoder[GetPlayerMatchStatsMessage] = deriveEncoder
  given Decoder[GetPlayerMatchStatsMessage] = deriveDecoder
