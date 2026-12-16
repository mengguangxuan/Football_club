package services.dressingroom

import cats.effect.IO
import java.sql.Connection
import services.dressingroom.api.ReviewMatchParticipationMessage
import io.circe.parser.decode
import io.circe.syntax.*
import java.time.Instant
import services.career.objects.{CareerEvent, CareerState, SeasonId}
import services.dressingroom.objects.{AthleteActionKind, PublicStatementChannel, PublicStatementStance, Relationship, RelationshipKind, RelationshipPerson}
import services.matches.objects.{DefensiveBlock, DefensiveInstructions, DetailedMatch, Formation, InPossessionRole, Lineup, LineupAssignment, Match, MatchClock, MatchId, MatchPlan, MatchResult, MatchState, OnLoss, OnRegain, OutOfPossessionRole, PassingStyle, PositionInstruction, PossessionInstructions, PressingTrigger, ProgressionFocus, Tactic, TacticId, TeamInstructions, TransitionInstructions}
import services.squad.objects.{AthleteId, Coach, CoachAppointment, CoachControl, CoachId, TeamId}

object TacticalRegression:
  private val expected = TeamInstructions(
      PossessionInstructions(PassingStyle.Mixed, ProgressionFocus.Flanks),
      DefensiveInstructions(DefensiveBlock.High, PressingTrigger.OnReception),
      TransitionInstructions(OnRegain.Counter, OnLoss.Regroup))

  def verifyCodecs(): Unit =
    val legacy = decode[TeamInstructions](
      """{"buildUp":"Wide","defence":"HighPress","transition":"Counter"}""")
    assert(legacy == Right(expected))
    assert(expected.asJson.as[TeamInstructions] == Right(expected))
    assert(decode[PositionInstruction]("""{"slotId":"rb","duty":"Cover"}""") ==
      Right(PositionInstruction("rb", InPossessionRole.OfferSupport, OutOfPossessionRole.Cover)))
    assert(decode[TeamInstructions](
      """{"inPossession":null,"buildUp":"Wide","defence":"HighPress","transition":"Counter"}""").isLeft)
    val oldInstructions = expected.asJson.mapObject(_.remove("mentality").remove("width").remove("adaptToScore"))
    assert(oldInstructions.as[TeamInstructions] == Right(expected))

  def verify(connection: Connection): IO[Unit] =
    verifyPlayingTimeConcerns(expected, connection)

  private def verifyPlayingTimeConcerns(instructions: TeamInstructions, connection: Connection): IO[Unit] =
    val home = TeamId("home")
    val away = TeamId("away")
    val at = Instant.parse("2026-08-01T12:00:00Z")
    val coachId = CoachId("coach")
    val athleteId = AthleteId("bench")
    val appointment = CoachAppointment(coachId, home, at.minusSeconds(86400), None, CoachControl.Player)
    val tactic = Tactic(TacticId("test"), 1, Formation(Vector.empty), instructions, Vector.empty)
    val plan = MatchPlan(home, Some(appointment), MatchClock(0, 0), tactic, Lineup(Vector.empty, Vector(athleteId)))
    val bench = DetailedMatch(MatchClock(90, 0), MatchResult(0, 0), Vector(plan), Vector.empty,
      Set.empty, 0, 0, Vector.empty, Vector.empty)
    val matches = (1 to 3).map { i =>
      Match(MatchId(s"match-$i"), SeasonId("season"), home, away, at.minusSeconds((3L - i) * 3600),
        MatchState.Finished(bench.score, Some(bench)))
    }.toVector
    val state = CareerState(at, 1L, Vector.empty, Vector.empty, Vector.empty, Vector.empty, Vector(appointment),
      Vector.empty, Vector.empty, matches, Vector.empty, Vector.empty)
    def review(current: CareerState, games: Vector[Match]) =
      val latest = current.copy(at = games.last.kickoff, matches = games)
      ReviewMatchParticipationMessage(latest, latest, games.last).plan(connection).map { change =>
        change.state -> change.events.collect { case CareerEvent.AthleteActed(action) => action.kind }
      }

    val appeared = plan.copy(effectiveAt = MatchClock(45, 1),
      lineup = Lineup(Vector(LineupAssignment("s1", athleteId)), Vector.empty))
    val returned = bench.copy(plans = Vector(plan, appeared))
    val next = matches.last.copy(id = MatchId("match-4"), kickoff = at.plusSeconds(3600),
      state = MatchState.Finished(returned.score, Some(returned)))
    val zeroSeconds = returned.copy(plans = Vector(plan, appeared, plan.copy(effectiveAt = MatchClock(45, 2))),
      appearances = Set(athleteId))
    val extended = matches ++ (4 to 9).map(i => matches.last.copy(id = MatchId(s"match-$i"), kickoff = at.plusSeconds(i * 3600L)))
    for
      second <- review(state, matches.take(2))
      third <- review(state, matches)
      (after, actions) = third
      zero <- review(after, matches :+ next.copy(state = MatchState.Finished(bench.score, Some(zeroSeconds))))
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
      assert(fourth._1.relationships.isEmpty && fourth._2.isEmpty)
      val statement = publicActions.collectFirst { case AthleteActionKind.SpeakPublicly(value) => value }.get
      assert(statement.channel == PublicStatementChannel.MediaInterview && statement.stance == PublicStatementStance.Criticism)
      assert(statement.matchId.contains(extended(5).id) && statement.about.contains(RelationshipPerson.Coach(coachId)))
      assert(escalated.relationships.exists(_.kind == RelationshipKind.Distrust))
      assert(ninth._2 == Vector(AthleteActionKind.RequestTransfer(home)))
