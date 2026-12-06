package services.football

import io.circe.parser.decode
import io.circe.syntax.*
import java.time.{Instant, LocalDate}
import services.football.objects.*
import services.football.utils.{MatchEngine, RelationshipRules, TacticalMovement}

object TacticalRegression:
  private val seeds = (1L to 48L).map(_ * 100003L)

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

    assert(receivers(PassingStyle.Short, ProgressionFocus.Right) == Set("home-right-near"))
    assert(receivers(PassingStyle.Direct, ProgressionFocus.Right) == Set("home-right-far"))
    assert(receivers(PassingStyle.Short, ProgressionFocus.Left) == Set("home-left-near"))

    val base = PitchPoint(55, 78)
    verifyRivalry()
    verifyPlayingTimeConcerns()

    val moved = TacticalMovement.attacking(base, InPossessionRole.Overlap, PitchPoint(45, 50))
    assert(moved.x > base.x && moved.y > base.y)
    assert(TacticalMovement.defensive(base, DefensiveBlock.High, regrouping = false).x >
      TacticalMovement.defensive(base, DefensiveBlock.Low, regrouping = false).x)
    assert(TacticalMovement.shouldPress(PressingTrigger.WideReception, moved))
    assert(!TacticalMovement.shouldPress(PressingTrigger.WideReception, PitchPoint(55, 50)))

    val transitionRuns = seeds.map(seed =>
      simulate(seed, PassingStyle.Short, ProgressionFocus.Right, OnLoss.CounterPress))
    assert(transitionRuns.exists { detail =>
      detail.events.exists(event => event.clock.minute == 15 && (event.action match
        case MatchAction.Pressure(_, _, _) => true
        case _ => false))
    })
    assert(transitionRuns.forall { detail =>
      detail.frames.map(f => (f.clock.minute, f.clock.sequence)) ==
        detail.frames.map(f => (f.clock.minute, f.clock.sequence)).sorted
    })
    val regroupRuns = seeds.map(seed =>
      simulate(seed, PassingStyle.Short, ProgressionFocus.Right, OnLoss.Regroup))
    assert(!regroupRuns.exists(_.events.exists(_.action.isInstanceOf[MatchAction.Pressure])))

  private def verifyRivalry(): Unit =
    val passer = AthleteId("home-carrier")
    val rival = AthleteId("home-right-near")
    val relationship = Relationship(TeamId("home"), RelationshipPerson.Player(passer), RelationshipPerson.Player(rival),
      RelationshipKind.Rivalry(Vector(RivalryFocus.Possession)))
    val comparable = seeds.flatMap { seed =>
      simulateExchange(seed, PassingStyle.Short, ProgressionFocus.Flanks, OnLoss.Regroup, Vector(relationship))._2
    }
    assert(comparable.exists(_.kind match
      case AthleteActionKind.AvoidPassingTo(_, _, teammate, instead) =>
        teammate == rival && instead == AthleteId("home-left-near")
      case _ => false
    ))
    assert(seeds.forall(seed =>
      simulateExchange(seed, PassingStyle.Short, ProgressionFocus.Right, OnLoss.Regroup, Vector(relationship))._2.isEmpty))

  private def verifyPlayingTimeConcerns(): Unit =
    val home = TeamId("home")
    val away = TeamId("away")
    val at = Instant.parse("2026-08-01T12:00:00Z")
    val coachId = CoachId("coach")
    val athleteId = AthleteId("bench")
    val appointment = CoachAppointment(coachId, home, at.minusSeconds(86400), None, CoachControl.Player)
    val (detail, _) = simulateExchange(1L, PassingStyle.Mixed, ProgressionFocus.Balanced, OnLoss.Regroup, Vector.empty)
    val first = detail.plans.head
    val plans = detail.plans.updated(0, first.copy(coach = Some(appointment),
      lineup = first.lineup.copy(substitutes = Vector(athleteId))))
    val bench = detail.copy(plans = plans)
    val matches = (1 to 3).map { i =>
      Match(MatchId(s"match-$i"), SeasonId("season"), home, away, at.minusSeconds((3L - i) * 3600),
        MatchState.Finished(bench.score, Some(bench)))
    }.toVector
    val state = CareerState(at, 1L, Vector.empty, Vector.empty, Vector.empty, Vector.empty, Vector(appointment),
      Vector.empty, Vector.empty, matches, Vector.empty, Vector.empty)
    val (after, actions) = RelationshipRules.afterMatch(state, matches.last)
    assert(RelationshipRules.afterMatch(state.copy(matches = matches.take(2)), matches(1))._2.map(_.kind) ==
      Vector(AthleteActionKind.RequestMeeting(coachId)))
    assert(actions.map(_.kind) == Vector(AthleteActionKind.RaisePlayingTimeConcern(coachId, matches.map(_.id))))
    assert(after.relationships == Vector(Relationship(home, RelationshipPerson.Player(athleteId), RelationshipPerson.Coach(coachId),
      RelationshipKind.PlayingTimeGrievance)))
    val returned = bench.copy(appearances = bench.appearances + athleteId)
    val next = matches.last.copy(id = MatchId("match-4"), kickoff = at.plusSeconds(3600),
      state = MatchState.Finished(returned.score, Some(returned)))
    val (reconciled, afterReturn) = RelationshipRules.afterMatch(after.copy(at = next.kickoff, matches = matches :+ next), next)
    assert(reconciled.relationships.isEmpty && afterReturn.isEmpty)

    val extended = matches ++ (4 to 9).map(i => matches.last.copy(id = MatchId(s"match-$i"), kickoff = at.plusSeconds(i * 3600L)))
    val sixth = extended(5)
    val (escalated, publicActions) = RelationshipRules.afterMatch(after.copy(at = sixth.kickoff, matches = extended.take(6)), sixth)
    val statement = publicActions.map(_.kind).collect { case AthleteActionKind.SpeakPublicly(value) => value }.head
    assert(statement.channel == PublicStatementChannel.MediaInterview && statement.stance == PublicStatementStance.Criticism)
    assert(statement.matchId.contains(sixth.id) && statement.about.contains(RelationshipPerson.Coach(coachId)))
    assert(escalated.relationships.exists(_.kind == RelationshipKind.Distrust))
    val ninth = extended.last
    val (_, transferActions) = RelationshipRules.afterMatch(escalated.copy(at = ninth.kickoff, matches = extended), ninth)
    assert(transferActions.map(_.kind) == Vector(AthleteActionKind.RequestTransfer(home)))

  private def receivers(style: PassingStyle, focus: ProgressionFocus): Set[String] =
    seeds.flatMap { seed =>
      simulate(seed, style, focus, OnLoss.Regroup).events.collect {
        case MatchEvent(MatchClock(14, _), MatchAction.Progression(TeamId("home"), _, receiver)) => receiver.value
      }
    }.toSet

  private def simulate(seed: Long, style: PassingStyle, focus: ProgressionFocus, onLoss: OnLoss): DetailedMatch =
    simulateExchange(seed, style, focus, onLoss, Vector.empty)._1

  private def simulateExchange(seed: Long, style: PassingStyle, focus: ProgressionFocus, onLoss: OnLoss,
    relationships: Vector[Relationship]
  ): (DetailedMatch, Vector[AthleteAction]) =
    val at = Instant.parse("2026-08-01T12:00:00Z")
    val home = TeamId("home")
    val away = TeamId("away")
    val coordinates = Vector(
      ("keeper", Position.Goalkeeper, PitchPoint(5, 50)),
      ("carrier", Position.CentralMidfield, PitchPoint(35, 50)),
      ("right-near", Position.Winger, PitchPoint(47, 78)),
      ("right-far", Position.Winger, PitchPoint(81, 81)),
      ("left-near", Position.Winger, PitchPoint(47, 22))
    ) ++ (1 to 6).map(index => (s"other-$index", Position.CentreBack, PitchPoint(20, 47 + index)))
    val slots = coordinates.map((id, position, point) => FormationSlot(id, position, point, point))
    val teamInstructions = TeamInstructions(PossessionInstructions(style, focus),
      DefensiveInstructions(DefensiveBlock.Mid, PressingTrigger.HoldShape), TransitionInstructions(OnRegain.Counter, onLoss))
    val tactic = Tactic(TacticId("test"), 1, Formation(slots), teamInstructions,
      slots.map(slot => PositionInstruction(slot.id, InPossessionRole.HoldPosition, OutOfPossessionRole.MaintainShape)))
    val clock = MatchClock(0, 0)
    def plan(team: TeamId): MatchPlan =
      val starters = slots.map(slot => LineupAssignment(slot.id, AthleteId(s"${team.value}-${slot.id}")))
      MatchPlan(team, None, clock, tactic, Lineup(starters, Vector.empty))
    val plans = Vector(plan(home), plan(away))
    val athletes = plans.flatMap(_.lineup.starters).map { slot =>
      val passing = if slot.slotId == "carrier" then 90 else 20
      Athlete(slot.athleteId, AthleteProfile(slot.athleteId.value, Some(LocalDate.of(2000, 1, 1)), Some(Foot.Right),
        Vector.empty, Set.empty), AthleteAttributes(passing, 60, 90, 60, 60, 70), AthleteCondition(90, None))
    }
    val initial = DetailedMatch(clock, MatchResult(0, 0), plans, athletes, athletes.map(_.id).toSet, 0, 0,
      Vector.empty, Vector.empty)
    val fixture = Match(MatchId("tactical"), SeasonId("season"), home, away, at, MatchState.Playing(initial))
    val state = CareerState(at, seed, athletes, Vector(Team(home, "Home"), Team(away, "Away")), Vector.empty,
      Vector.empty, Vector.empty, Vector.empty, Vector(tactic), Vector(fixture), Vector.empty, Vector.empty)
    MatchEngine.advance(state.copy(relationships = relationships), fixture, initial)
