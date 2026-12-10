package services.dressingroom

import io.circe.parser.decode
import io.circe.syntax.*
import java.time.Instant
import services.career.objects.{CareerState, SeasonId}
import services.dressingroom.objects.{AthleteActionKind, PublicStatementChannel, PublicStatementStance, Relationship, RelationshipKind, RelationshipPerson}
import services.matches.objects.{DefensiveBlock, DefensiveInstructions, DetailedMatch, Formation, InPossessionRole, Lineup, Match, MatchClock, MatchId, MatchPlan, MatchResult, MatchState, OnLoss, OnRegain, OutOfPossessionRole, PassingStyle, PositionInstruction, PossessionInstructions, PressingTrigger, ProgressionFocus, Tactic, TacticId, TeamInstructions, TransitionInstructions}
import services.squad.objects.{AthleteId, Coach, CoachAppointment, CoachControl, CoachId, TeamId}
import services.squad.objects.apiTypes.SquadAt
import services.dressingroom.utils.RelationshipRules

object TacticalRegression:
  def verify(): Unit =
    val legacy = decode[TeamInstructions](
      """{"buildUp":"Wide","defence":"HighPress","transition":"Counter"}""")
    val expected = TeamInstructions(
      PossessionInstructions(PassingStyle.Mixed, ProgressionFocus.Flanks),
      DefensiveInstructions(DefensiveBlock.High, PressingTrigger.OnReception),
      TransitionInstructions(OnRegain.Counter, OnLoss.Regroup))
    assert(legacy == Right(expected))
    assert(expected.asJson.as[TeamInstructions] == Right(expected))
    assert(decode[PositionInstruction]("""{"slotId":"rb","duty":"Cover"}""") ==
      Right(PositionInstruction("rb", InPossessionRole.OfferSupport, OutOfPossessionRole.Cover)))
    assert(decode[TeamInstructions](
      """{"inPossession":null,"buildUp":"Wide","defence":"HighPress","transition":"Counter"}""").isLeft)
    val oldInstructions = expected.asJson.mapObject(_.remove("mentality").remove("width").remove("adaptToScore"))
    assert(oldInstructions.as[TeamInstructions] == Right(expected))
    verifyPlayingTimeConcerns(expected)

  private def verifyPlayingTimeConcerns(instructions: TeamInstructions): Unit =
    val home = TeamId("home")
    val away = TeamId("away")
    val at = Instant.parse("2026-08-01T12:00:00Z")
    val coachId = CoachId("coach")
    val athleteId = AthleteId("bench")
    val appointment = CoachAppointment(coachId, home, at.minusSeconds(86400), None, CoachControl.Player)
    val squads = Map(home -> SquadAt(Some(appointment), Set.empty, Set.empty))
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
    val (after, actions) = RelationshipRules.afterMatch(state, matches.last, squads)
    assert(RelationshipRules.afterMatch(state.copy(matches = matches.take(2)), matches(1), squads)._2.map(_.kind) ==
      Vector(AthleteActionKind.RequestMeeting(coachId)))
    assert(actions.map(_.kind) == Vector(AthleteActionKind.RaisePlayingTimeConcern(coachId, matches.map(_.id))))
    assert(after.relationships == Vector(Relationship(home, RelationshipPerson.Player(athleteId), RelationshipPerson.Coach(coachId),
      RelationshipKind.PlayingTimeGrievance)))
    val returned = bench.copy(appearances = bench.appearances + athleteId)
    val next = matches.last.copy(id = MatchId("match-4"), kickoff = at.plusSeconds(3600),
      state = MatchState.Finished(returned.score, Some(returned)))
    val (reconciled, afterReturn) = RelationshipRules.afterMatch(after.copy(at = next.kickoff, matches = matches :+ next), next, squads)
    assert(reconciled.relationships.isEmpty && afterReturn.isEmpty)

    val extended = matches ++ (4 to 9).map(i => matches.last.copy(id = MatchId(s"match-$i"), kickoff = at.plusSeconds(i * 3600L)))
    val sixth = extended(5)
    val (escalated, publicActions) = RelationshipRules.afterMatch(after.copy(at = sixth.kickoff, matches = extended.take(6)), sixth, squads)
    val statement = publicActions.map(_.kind).collect { case AthleteActionKind.SpeakPublicly(value) => value }.head
    assert(statement.channel == PublicStatementChannel.MediaInterview && statement.stance == PublicStatementStance.Criticism)
    assert(statement.matchId.contains(sixth.id) && statement.about.contains(RelationshipPerson.Coach(coachId)))
    assert(escalated.relationships.exists(_.kind == RelationshipKind.Distrust))
    val ninth = extended.last
    val (_, transferActions) = RelationshipRules.afterMatch(escalated.copy(at = ninth.kickoff, matches = extended), ninth, squads)
    assert(transferActions.map(_.kind) == Vector(AthleteActionKind.RequestTransfer(home)))
