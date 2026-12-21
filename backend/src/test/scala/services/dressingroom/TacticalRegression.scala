package services.dressingroom

import services.competition.objects.SeasonId
import cats.effect.IO
import java.sql.Connection
import services.dressingroom.api.ReviewMatchParticipationMessage
import java.time.Instant
import services.career.objects.{CareerEvent, CareerState}
import services.dressingroom.objects.{AthleteActionKind, PublicStatementChannel, PublicStatementStance, Relationship, RelationshipKind, RelationshipPerson}
import services.matches.objects.*
import services.athlete.objects.AthleteId
import services.squad.objects.{Coach, CoachAppointment, CoachControl, CoachId, TeamId}

object TacticalRegression:
  def verify(connection: Connection): IO[Unit] =
    verifyPlayingTimeConcerns(TeamInstructions.default, connection)

  private def verifyPlayingTimeConcerns(instructions: TeamInstructions, connection: Connection): IO[Unit] =
    val home = TeamId("home")
    val away = TeamId("away")
    val at = Instant.parse("2026-08-01T12:00:00Z")
    val coachId = CoachId("coach")
    val athleteId = AthleteId("bench")
    val appointment = CoachAppointment(coachId, home, at.minusSeconds(86400), None, CoachControl.Player)
    val tactic = Tactic(TacticId("test"), 1, Formation(Vector.empty), instructions)
    val plan = MatchPlan(home, Some(appointment), MatchClock(0, 0), tactic, Lineup(Vector.empty, Vector(athleteId)))
    def unused(id: MatchId) = Player(id, home, athleteId, false, 0, LineupStatus.Substitute)
    val bench = DetailedMatch(MatchClock(5400000, 0), ManagerPhase.FullTime, MatchResult(0, 0), Vector(plan),
      Vector.empty, Vector.empty, 0, 0, Vector.empty)
    val matches = (1 to 3).map { i =>
      Match(MatchId(s"match-$i"), SeasonId("season"), home, away, at.minusSeconds((3L - i) * 3600),
        MatchState.Finished(bench.score, Some(bench.copy(players = Vector(unused(MatchId(s"match-$i")))))))
    }.toVector
    val state = CareerState(at, 1L, Vector.empty, Vector.empty, Vector.empty, Vector.empty, Vector(appointment),
      Vector.empty, Vector.empty, matches, Vector.empty, Vector.empty)
    def review(current: CareerState, games: Vector[Match]) =
      val latest = current.copy(at = games.last.kickoff, matches = games)
      ReviewMatchParticipationMessage(latest, latest, games.last).plan(connection).map { change =>
        change.state -> change.events.collect { case CareerEvent.AthleteActed(action) => action.kind }
      }

    val id = MatchId("match-4")
    val entered = unused(id).copy(enteredMs = Some(2700000), leftMs = Some(5400000),
      playedMs = 2700000, status = LineupStatus.OnField("s1"))
    val returned = bench.copy(players = Vector(entered))
    val next = matches.last.copy(id = id, kickoff = at.plusSeconds(3600),
      state = MatchState.Finished(returned.score, Some(returned)))
    val zeroSeconds = returned.copy(players = Vector(entered.copy(enteredMs = Some(5400000), playedMs = 0)))
    val oneMs = returned.copy(players = Vector(entered.copy(enteredMs = Some(5399999), playedMs = 1)))
    val extended = matches ++ (4 to 9).map { i =>
      val later = MatchId(s"match-$i")
      matches.last.copy(id = later, kickoff = at.plusSeconds(i * 3600L),
        state = MatchState.Finished(bench.score, Some(bench.copy(players = Vector(unused(later))))))
    }
    for
      second <- review(state, matches.take(2))
      third <- review(state, matches)
      (after, actions) = third
      zero <- review(after, matches :+ next.copy(state = MatchState.Finished(bench.score, Some(zeroSeconds))))
      brief <- review(after, matches :+ next.copy(state = MatchState.Finished(bench.score, Some(oneMs))))
      fourth <- review(after, matches :+ next)
      sixth <- review(after, extended.take(6))
      (escalated, publicActions) = sixth
      ninth <- review(escalated, extended)
    yield
      assert(second._2 == Vector(AthleteActionKind.RequestMeeting(coachId)))
      assert(actions == Vector(AthleteActionKind.RaisePlayingTimeConcern(coachId, matches.map(_.id))))
      assert(after.relationships == Vector(Relationship(home, RelationshipPerson.Player(athleteId), RelationshipPerson.Coach(coachId),
        RelationshipKind.PlayingTimeGrievance)))
      assert(zero._1.relationships == after.relationships)
      assert(brief._1.relationships.isEmpty)
      assert(fourth._1.relationships.isEmpty && fourth._2.isEmpty)
      val statement = publicActions.collectFirst { case AthleteActionKind.SpeakPublicly(value) => value }.get
      assert(statement.channel == PublicStatementChannel.MediaInterview && statement.stance == PublicStatementStance.Criticism)
      assert(statement.matchId.contains(extended(5).id) && statement.about.contains(RelationshipPerson.Coach(coachId)))
      assert(escalated.relationships.exists(_.kind == RelationshipKind.Distrust))
      assert(ninth._2 == Vector(AthleteActionKind.RequestTransfer(home)))
