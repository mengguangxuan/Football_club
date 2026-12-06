package services.football

import io.circe.parser.decode
import io.circe.syntax.*
import java.time.{Instant, LocalDate}
import services.football.objects.*
import services.football.utils.{CoachTactics, MatchEngine, RelationshipRules, TacticalMovement}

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
    verifyCoachTactics(expected)

    val shortRight = passTargets(PassingStyle.Short, ProgressionFocus.Right)
    val directRight = passTargets(PassingStyle.Direct, ProgressionFocus.Right)
    val shortLeft = passTargets(PassingStyle.Short, ProgressionFocus.Left)
    assert(shortRight.nonEmpty && directRight.nonEmpty && shortLeft.nonEmpty,
      s"Expected early pass targets for each plan: short right ${shortRight.size}, direct right ${directRight.size}, short left ${shortLeft.size}")
    assert(mean(shortRight.map(_.y)) > 60 && mean(shortLeft.map(_.y)) < 40, "Pass targets should favor the chosen flank")
    val directDepth = mean(directRight.map(_.x))
    val shortDepth = mean(shortRight.map(_.x))
    assert(directDepth > shortDepth + 10, s"Direct pass depth $directDepth should exceed short pass depth $shortDepth")

    val base = PitchPoint(55, 78)
    verifyRivalry()
    verifyContinuity()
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
      detail.events.exists(event => event.action match
        case MatchAction.Pressure(_, _, _) => true
        case _ => false)
    }, "Counterpress should produce pressure during a turnover")
    assert(transitionRuns.forall { detail =>
      detail.frames.map(f => (f.clock.minute, f.clock.second.getOrElse(0), f.clock.sequence)) ==
        detail.frames.map(f => (f.clock.minute, f.clock.second.getOrElse(0), f.clock.sequence)).sorted
    })
    val regroupRuns = seeds.map(seed =>
      simulate(seed, PassingStyle.Short, ProgressionFocus.Right, OnLoss.Regroup))
    assert(!regroupRuns.exists(_.events.exists(_.action.isInstanceOf[MatchAction.Pressure])), "Regroup with HoldShape should avoid pressing")
    assert(transitionRuns.exists(_.events.exists(_.action.isInstanceOf[MatchAction.Carry])), "Expected at least one carry")
    assert(transitionRuns.exists(_.events.exists(_.action.isInstanceOf[MatchAction.Stop])), "Expected at least one stop")
    assert(transitionRuns.exists(_.events.sliding(2).exists {
      case Vector(a, b) => a.action.isInstanceOf[MatchAction.Progression] && b.action.isInstanceOf[MatchAction.Stop]
      case _ => false
    }), "A completed pass should sometimes be followed by controlling the ball")

  private def verifyCoachTactics(base: TeamInstructions): Unit =
    import CoachTactics.*
    val oldInstructions = base.asJson.mapObject(_.remove("mentality").remove("width").remove("adaptToScore"))
    assert(oldInstructions.as[TeamInstructions] == Right(base))
    val fixed = base.copy(mentality = Some(Mentality.Cautious), width = Some(TeamWidth.Narrow), adaptToScore = Some(false))
    val adaptive = fixed.copy(adaptToScore = Some(true))
    assert(mentality(fixed, -1, 85) == mentality(fixed, 1, 85))
    assert(mentality(adaptive, -1, 85) > mentality(adaptive, -1, 10))
    assert(mentality(adaptive, 1, 85) < mentality(adaptive, 1, 10))
    assert(mentality(adaptive, 0, 85) == mentality(fixed, 0, 85))

    val slot = PitchPoint(55, 78)
    val at = PitchPoint(50, 50)
    val narrow = formationAnchor(slot, at, fixed, 0.0, attacking = true)
    val wide = formationAnchor(slot, at, fixed.copy(width = Some(TeamWidth.Wide)), 0.0, attacking = true)
    assert(wide.y > narrow.y)
    assert(formationAnchor(slot, at, fixed, 0.6, attacking = true).x > narrow.x)

    val target = PitchPoint(85, 50)
    val covered = laneDanger(at, target, Vector(Runner(PitchPoint(74, 52), 7)), 28)
    val clear = laneDanger(at, target, Vector(Runner(PitchPoint(74, 70), 7)), 28)
    assert(covered > clear)

  private def verifyRivalry(): Unit =
    val passer = AthleteId("home-carrier")
    val rival = AthleteId("home-right-near")
    val relationship = Relationship(TeamId("home"), RelationshipPerson.Player(passer), RelationshipPerson.Player(rival),
      RelationshipKind.Rivalry(Vector(RivalryFocus.Possession)))
    val comparable = seeds.flatMap { seed =>
      simulateExchange(seed, PassingStyle.Short, ProgressionFocus.Flanks, OnLoss.Regroup, Vector(relationship),
        openFlanks)._2
    }
    assert(comparable.exists(_.kind match
      case AthleteActionKind.AvoidPassingTo(_, _, teammate, instead) =>
        teammate == rival && instead == AthleteId("home-left-near")
      case _ => false
    ), "A rivalry should sometimes redirect a pass between similarly rated options")

  private def verifyContinuity(): Unit =
    val home = TeamId("home")
    val passer = AthleteId("home-carrier")
    val receiver = AthleteId("home-left-near")
    val target = PitchPoint(47, 22)
    val (detail, _) = simulateExchange(1L, PassingStyle.Short, ProgressionFocus.Left, OnLoss.Regroup, Vector.empty,
      initial =>
        val field = initial.field.get
        val homePlayers = initial.plans.head.lineup.starters.map(_.athleteId).toSet
        val positions = field.players.map { player =>
          if homePlayers.contains(player.athleteId) then player
          else player.copy(point = PitchPoint(85, 70))
        }
        initial.copy(clock = MatchClock(15, 0), field = Some(field.copy(players = positions,
          ball = MatchBall.Passing(passer, PitchPoint(42, 22), target)))))
    assert(detail.events.take(2).map(_.action) ==
      Vector(MatchAction.Progression(home, passer, receiver), MatchAction.Stop(home, receiver)),
      s"In-flight pass should resume and be controlled: ${detail.events.take(2)}")
    assert(detail.events.take(2).map(_.clock.second) == Vector(Some(5), Some(10)))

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

  private def mean(values: Seq[Double]): Double = values.sum / values.size

  private def passTargets(style: PassingStyle, focus: ProgressionFocus): Seq[PitchPoint] =
    seeds.flatMap { seed =>
      simulateExchange(seed, style, focus, OnLoss.Regroup, Vector.empty, openFlanks)._1.events.collectFirst {
        case MatchEvent(clock, MatchAction.Pass(TeamId("home"), AthleteId("home-carrier"), target))
          if clock.minute == 0 && clock.second.contains(5) => target
      }
    }

  private def openFlanks(initial: DetailedMatch): DetailedMatch =
    val away = initial.plans.last.lineup.starters.map(_.athleteId).toSet
    val field = initial.field.get
    val players = field.players.map { player =>
      if away.contains(player.athleteId) then
        player.copy(point = PitchPoint(player.point.x.max(80), 50 + (player.point.y - 50) * 0.25))
      else player
    }
    initial.copy(field = Some(field.copy(players = players)))

  private def simulate(seed: Long, style: PassingStyle, focus: ProgressionFocus, onLoss: OnLoss): DetailedMatch =
    simulateExchange(seed, style, focus, onLoss, Vector.empty)._1

  private def simulateExchange(seed: Long, style: PassingStyle, focus: ProgressionFocus, onLoss: OnLoss,
    relationships: Vector[Relationship], prepare: DetailedMatch => DetailedMatch = identity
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
    val players = plans.flatMap { plan =>
      plan.lineup.starters.zip(slots).map { (assignment, slot) =>
        val point = if plan.teamId == home then slot.inPossession else TacticalMovement.turn(slot.outOfPossession)
        PlayerPosition(assignment.athleteId, point)
      }
    }
    val field = MatchField(players, MatchBall.Held(AthleteId("home-carrier"), false), home, -60)
    val initial = prepare(DetailedMatch(clock, MatchResult(0, 0), plans, athletes, athletes.map(_.id).toSet, 0, 0,
      Vector.empty, Vector.empty, Some(field)))
    val fixture = Match(MatchId("tactical"), SeasonId("season"), home, away, at, MatchState.Playing(initial))
    val state = CareerState(at, seed, athletes, Vector(Team(home, "Home"), Team(away, "Away")), Vector.empty,
      Vector.empty, Vector.empty, Vector.empty, Vector(tactic), Vector(fixture), Vector.empty, Vector.empty)
    val (detail, actions, _) = MatchEngine.advance(state.copy(relationships = relationships), fixture, initial)
    detail -> actions
