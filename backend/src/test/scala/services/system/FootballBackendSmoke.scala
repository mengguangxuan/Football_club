package services.system

import services.matches.objects.TimelineFactCodec.given

import cats.effect.{IO, IOApp, Resource}
import io.circe.{Decoder, Encoder, Json}
import io.circe.parser.decode
import io.circe.syntax.*
import java.nio.file.{Files, Path}
import java.time.{Instant, LocalDate}
import scala.util.Using
import services.career.objects.{CareerEvent, CareerId, CareerSetup, CareerSnapshot, CareerState, CareerTimeline, CompetitionSeason, PointsRule, SeasonId, Standing}
import services.dressingroom.objects.{AthleteAction, AthleteActionKind, CoachConversation, ConversationSpeaker, PublicStatement, PublicStatementChannel, PublicStatementStance, RelationshipKind, RelationshipPerson, RivalryFocus}
import services.matches.objects.*
import services.squad.objects.{Athlete, AthleteAttributes, AthleteCondition, AthleteId, AthleteProfile, BoardAmbition, Coach, CoachAppointment, CoachControl, CoachId, Foot, Position, PositionProficiency, SquadMembership, Team, TeamBoard, TeamId}
import services.training.objects.{FoundationExercise, TrainingContent, TrainingId}
import services.career.api.*
import services.career.objects.apiTypes.{WorldUpdate, WorldWrite}
import services.career.routes.CareerRoutes
import services.career.tables.WorldFrameTable.{WorldFrameTable, WorldFrameTableInitializer}
import services.dressingroom.api.*
import services.dressingroom.routes.DressingRoomRoutes
import services.matches.api.*
import services.matches.objects.apiTypes.{MatchPlayerAnalysis, MatchReport}
import services.matches.routes.MatchRoutes
import services.squad.api.TransferAthleteMessage
import services.squad.routes.SquadRoutes
import services.training.api.ScheduleTrainingMessage
import services.training.routes.TrainingRoutes

object FootballBackendSmoke extends IOApp.Simple:
  private val home = TeamId("home")
  private val away = TeamId("away")
  private val coach = CoachId("coach")
  private val world = CareerId("smoke")
  private val season = SeasonId("season")
  private val fixture = MatchId("fixture")
  private val start = Instant.parse("2026-08-01T09:00:00Z")
  private val kickoff = start.plusSeconds(7200)
  private val tacticId = TacticId("wide")
  private val positions = Vector(Position.Goalkeeper) ++ Vector.fill(4)(Position.CentreBack) ++
    Vector.fill(3)(Position.CentralMidfield) ++ Vector.fill(3)(Position.Striker)

  def run: IO[Unit] =
    val databaseFile = Resource.make(IO.blocking {
      val target = Files.createDirectories(Path.of("target"))
      Files.createTempFile(target, "football-smoke-", ".sqlite3")
    })(path => IO.blocking(Files.deleteIfExists(path)).void)
    databaseFile.use { path =>
      val database = new Database(path)
      database.initialize(WorldFrameTableInitializer.initialize) *> exercise(database) *> AccountBackendSmoke.run(database)
    }

  private def exercise(database: Database): IO[Unit] =
    val routes = (CareerRoutes.apiMessages ++ MatchRoutes.apiMessages ++ TrainingRoutes.apiMessages ++
      DressingRoomRoutes.apiMessages ++ SquadRoutes.apiMessages).map(route => route.name -> route).toMap

    def send[A: Encoder, R: Decoder](name: String, message: A): IO[R] =
      database.run(connection => routes(name).run(message.asJson.noSpaces, connection)).map { case (status, json) =>
        assert(status == 200, s"$name returned $status: $json")
        json.as[R].fold(throw _, identity)
      }

    def reject[A: Encoder](name: String, message: A, expected: Int): IO[Unit] =
      database.run(connection => routes(name).run(message.asJson.noSpaces, connection)).map { case (status, json) =>
        assert(status == expected, s"$name returned $status: $json")
      }

    def write(update: WorldUpdate, operation: String): WorldWrite = WorldWrite(world, update.revision, operation)
    val homeRoster = roster(home).zipWithIndex.map {
      case (player, 5) => player.copy(attributes = player.attributes.copy(passing = 85), condition = AthleteCondition(60, None))
      case (player, 6) => player.copy(attributes = player.attributes.copy(passing = 84))
      case (player, _) => player
    }
    val awayRoster = roster(away)
    val athletes = homeRoster ++ awayRoster
    val board = TeamBoard("Chairperson", BoardAmbition.AvoidRelegation)
    val setup = CareerSetup(start, 91, athletes, Vector(Team(home, "Home", Some(board)), Team(away, "Away")),
      Vector(Coach(coach, "Coach")),
      athletes.map(a => SquadMembership(a.id, if homeRoster.contains(a) then home else away, start, None)),
      Vector(CoachAppointment(coach, home, start, None, CoachControl.Player)))
    val slots = positions.zipWithIndex.map { (position, index) =>
      val point = PitchPoint(5 + index * 8, 20 + (index % 4) * 20)
      FormationSlot(s"s$index", position, point, point)
    }
    val tactic = Tactic(tacticId, 1, Formation(slots),
      TeamInstructions(PossessionInstructions(PassingStyle.Short, ProgressionFocus.Right),
        DefensiveInstructions(DefensiveBlock.Mid, PressingTrigger.WideReception),
        TransitionInstructions(OnRegain.Counter, OnLoss.Regroup)),
      Vector(PositionInstruction("s10", InPossessionRole.Overlap, OutOfPossessionRole.Cover)))
    val a = selection(homeRoster)
    val b = selection(awayRoster)
    val revised = tactic.copy(version = 2, instructions = tactic.instructions.copy(
      mentality = Some(Mentality.Attacking), width = Some(TeamWidth.Wide), adaptToScore = Some(true)))
    val substitute = homeRoster.last.id
    val trainingId = TrainingId("recovery")
    val playerStatement = "Will I start?"
    val coachReply = "  I'll see how training goes.\nLet's talk after the session.  "

    val awayBench = awayRoster.last.id
    val awayOff = awayRoster(10).id
    def correctStarters(opened: WorldUpdate): IO[WorldUpdate] =
      val correction = b.copy(lineup = Lineup(b.lineup.starters.updated(10, LineupAssignment("s10", awayBench)), Vector.empty))
      for
        corrected <- send[ChangeMatchPlanMessage, WorldUpdate]("changematchplan",
          ChangeMatchPlanMessage(write(opened, "correct-start"), fixture, away, correction))
        correctedFixture <- send[GetMatchMessage, Match]("getmatch", GetMatchMessage(world, fixture, None))
        correctedDetail = correctedFixture.state match
          case MatchState.Playing(detail) => detail
          case _ => throw new AssertionError("Expected a pre-simulation lineup")
        registered <- database.run(GetMatchPlayersMessage(fixture, correctedDetail, away).plan)
        _ <- IO {
          val detail = correctedDetail
          assert(registered.forall(p => p.playedSeconds == 0 && !p.started))
          assert(registered.exists(p => p.athleteId == awayOff && p.status == LineupStatus.Substitute))
          assert(registered.exists(p => p.athleteId == awayBench && p.status == LineupStatus.OnField("s10")))
          assert(detail.events.isEmpty && detail.plans.size == 2 && detail.appearances.isEmpty)
          assert(detail.substitutionsAway == 0 && detail.plans.last.lineup.substitutes == Vector(awayOff))
        }
        restored <- send[ChangeMatchPlanMessage, WorldUpdate]("changematchplan",
          ChangeMatchPlanMessage(write(corrected, "restore-start"), fixture, away, b))
        ready <- send[ChangeMatchPlanMessage, WorldUpdate]("changematchplan",
          ChangeMatchPlanMessage(write(restored, "final-start"), fixture, away,
            correction.copy(lineup = correction.lineup.copy(substitutes = Vector(awayOff)))))
      yield ready

    def verifyBreak(changed: WorldUpdate): IO[Unit] =
      for
        afterChange <- send[GetMatchMessage, Match]("getmatch", GetMatchMessage(world, fixture, None))
        atBreak = afterChange.state match
          case MatchState.Playing(detail) => detail
          case _ => throw new AssertionError("Expected half-time")
        atBreakPlayers <- database.run(GetMatchPlayersMessage(fixture, atBreak, home).plan)
        _ <- IO {
          val off = atBreakPlayers.find(_.athleteId == homeRoster(10).id).get
          val on = atBreakPlayers.find(_.athleteId == substitute).get
          assert(off.started && off.status == LineupStatus.Withdrawn && off.playedSeconds == 2700)
          assert(!on.started && on.status == LineupStatus.OnField("s10") && on.playedSeconds == 0)
          assert(!atBreak.appearances.contains(substitute) && atBreak.substitutionsHome == 1)
        }
      yield ()

    def verifySecondSeason(finished: WorldUpdate, result: Match, firstSnapshot: CareerSnapshot, actions: Vector[AthleteAction]): IO[Unit] =
      val secondSeason = SeasonId("second-season")
      val secondKickoff = start.plusSeconds(172800)
      val summaryId = MatchId("summary-fixture")
      for
        _ <- reject("getworldattime", GetWorldAtTimeMessage(world, secondKickoff), 400)
        next <- send[AddSeasonMessage, WorldUpdate]("addseason", AddSeasonMessage(write(finished, "second-season"),
          CompetitionSeason(secondSeason, "Second season", secondKickoff, secondKickoff.plusSeconds(86400),
            Set(home, away), PointsRule(3, 1, 0))))
        reachedNext <- send[AdvanceWorldMessage, WorldUpdate]("advanceworld",
          AdvanceWorldMessage(write(next, "second-season-opening"), secondKickoff))
        transferred <- send[TransferAthleteMessage, WorldUpdate]("transferathlete",
          TransferAthleteMessage(write(reachedNext, "transfer"), homeRoster.head.id, away))
        oldMatch <- send[GetMatchMessage, Match]("getmatch", GetMatchMessage(world, fixture, None))
        newTable <- send[GetStandingsMessage, Vector[Standing]]("getstandings", GetStandingsMessage(world, secondSeason, None))
        _ <- IO {
          assert(oldMatch == result)
          assert(newTable.forall(_.played == 0))
        }
        _ <- verifyReplayStorage(database, firstSnapshot, result)
        snapshot <- send[GetWorldMessage, CareerSnapshot]("getworld", GetWorldMessage(world, Some(transferred.revision)))
        statement = PublicStatement(PublicStatementChannel.SocialMedia, PublicStatementStance.Apology,
          "  我应该先和队友沟通。\n对此我向大家道歉。  ", Some(RelationshipPerson.Player(homeRoster(5).id)), Some(fixture))
        spoken = AthleteAction(homeRoster(6).id, home, snapshot.state.at, AthleteActionKind.SpeakPublicly(statement), None)
        actionEvents = Vector(CareerEvent.AthleteActed(spoken), CareerEvent.AthleteActed(actions.head))
        nextRevision = snapshot.revision + 1
        _ <- database.run(connection => WorldFrameTable.append(connection, world,
          Vector(snapshot.copy(revision = nextRevision, events = actionEvents)), "public-smoke", "{}",
          WorldUpdate(world, nextRevision, actionEvents)))
        public <- send[GetAthleteActionsMessage, Vector[AthleteAction]]("getathleteactions",
          GetAthleteActionsMessage(world, home, Some(true)))
        _ <- IO {
          assert(public == Vector(spoken))
          assert(statement.asJson.hcursor.get[String]("channel") == Right("SocialMedia"))
          val rivalry: RelationshipKind = RelationshipKind.Rivalry(Vector(RivalryFocus.Possession))
          assert(rivalry.asJson.hcursor
            .downField("Rivalry").get[Vector[String]]("focus") == Right(Vector("Possession")))
          assert(Json.obj("Possession" -> Json.obj()).as[RivalryFocus] == Right(RivalryFocus.Possession))
        }
        scheduled <- send[ScheduleMatchMessage, WorldUpdate]("schedulematch",
          ScheduleMatchMessage(WorldWrite(world, nextRevision, "schedule-summary"), summaryId, secondSeason, home, away, secondKickoff))
        resolve = ResolveMatchSummaryMessage(write(scheduled, "resolve-summary"), summaryId)
        update <- send[ResolveMatchSummaryMessage, WorldUpdate]("resolvematchsummary", resolve)
        retry <- send[ResolveMatchSummaryMessage, WorldUpdate]("resolvematchsummary", resolve)
        summary <- send[GetMatchMessage, Match]("getmatch", GetMatchMessage(world, summaryId, None))
        _ <- reject("resolvematchsummary", ResolveMatchSummaryMessage(write(update, "resolve-again"), summaryId), 409)
      yield
        assert(retry == update && update.events == Vector(CareerEvent.MatchFinished(summaryId)))
        summary.state match
          case MatchState.Finished(_, None) => ()
          case _ => throw new AssertionError("Expected a finished match without replay details")

    for
      _ <- reject("createworld", CreateWorldMessage(world, "invalid-board", setup.copy(
        teams = Vector(Team(home, "Home", Some(board.copy(chairperson = " "))), Team(away, "Away")))), 400)
      initial <- send[CreateWorldMessage, WorldUpdate]("createworld", CreateWorldMessage(world, "create", setup))
      added <- send[AddSeasonMessage, WorldUpdate]("addseason", AddSeasonMessage(write(initial, "season"),
        CompetitionSeason(season, "League", start, start.plusSeconds(86400), Set(home, away), PointsRule(3, 1, 0))))
      saved <- send[SaveTacticMessage, WorldUpdate]("savetactic", SaveTacticMessage(write(added, "tactic"), tactic))
      scheduled <- send[ScheduleMatchMessage, WorldUpdate]("schedulematch",
        ScheduleMatchMessage(write(saved, "fixture"), fixture, season, home, away, kickoff))
      analysisRequest = GetMatchAnalysisMessage(world, fixture)
      _ <- reject("getmatchanalysis", analysisRequest, 409)
      _ <- reject("getmatchanalysis", analysisRequest.copy(matchId = MatchId("missing")), 404)
      trained <- send[ScheduleTrainingMessage, WorldUpdate]("scheduletraining",
        ScheduleTrainingMessage(write(scheduled, "training"), trainingId, home, start.plusSeconds(60),
          start.plusSeconds(1800), TrainingContent.Foundation(FoundationExercise.Recovery), Set(substitute, homeRoster(5).id, homeRoster(6).id)))
      _ <- reject("advanceworld", AdvanceWorldMessage(write(scheduled, "stale"), kickoff), 409)
      recorded <- send[RecordConversationMessage, WorldUpdate]("recordconversation",
        RecordConversationMessage(write(trained, "conversation"), home, homeRoster.head.id, playerStatement, coachReply))
      question = TalkToPlayerMessage(write(recorded, "coach-chat"), home, homeRoster.head.id, "  下一场首发你准备好了吗？  ")
      _ <- reject("talktoplayer", question.copy(athleteId = awayRoster.head.id), 400)
      chatted <- send[TalkToPlayerMessage, WorldUpdate]("talktoplayer", question)
      duplicate <- send[TalkToPlayerMessage, WorldUpdate]("talktoplayer", question)
      reached <- send[AdvanceWorldMessage, WorldUpdate]("advanceworld", AdvanceWorldMessage(write(chatted, "calendar"), kickoff))
      past <- send[GetWorldAtTimeMessage, CareerSnapshot]("getworldattime", GetWorldAtTimeMessage(world, start.plusSeconds(1800)))
      actions <- send[GetAthleteActionsMessage, Vector[AthleteAction]]("getathleteactions", GetAthleteActionsMessage(world, home))
      awayActions <- send[GetAthleteActionsMessage, Vector[AthleteAction]]("getathleteactions", GetAthleteActionsMessage(world, away))
      _ <- IO {
        assert(reached.revision == chatted.revision + 2)
        assert(chatted == duplicate && past.state.conversations.size == 2)
        assert(past.state.teams == setup.teams)
        assert(Team(away, "Away").asJson.hcursor.downField("board").failed)
        assert(past.state.athletes.find(_.id == substitute).exists(_.condition.fitness == 94))
        assert(past.state.athletes.find(_.id == homeRoster(5).id).exists(_.condition.fitness == 67))
        assert(past.state.relationships.exists(r => r.from == RelationshipPerson.Player(homeRoster(5).id) &&
          r.to == RelationshipPerson.Player(homeRoster(6).id) && r.kind.isInstanceOf[RelationshipKind.Rivalry]))
        val legacyState = past.state.asJson.mapObject(_.remove("relationships"))
        assert(legacyState.as[CareerState] == Right(past.state.copy(relationships = Vector.empty)))
        assert(actions == Vector(AthleteAction(homeRoster(5).id, home, start.plusSeconds(930),
          AthleteActionKind.LeaveTrainingEarly(trainingId), Some(RelationshipPerson.Player(homeRoster(6).id)))))
        assert(awayActions.isEmpty && past.events.contains(CareerEvent.AthleteActed(actions.head)))
        val conversation = past.state.conversations.head
        assert(conversation.playerStatement == playerStatement && conversation.coachReply == coachReply)
        assert(conversation.coach.coachId == coach && conversation.at == start)
        val legacy = conversation.asJson.mapObject(_.remove("initiatedBy").add("commitment", Json.Null)
          .add("priorMatchIds", Json.arr()))
        assert(legacy.as[CoachConversation] == Right(conversation))
        val initiated = past.state.conversations.last
        assert(initiated.initiatedBy.contains(ConversationSpeaker.Coach))
        assert(initiated.coachReply == question.message && initiated.playerStatement.contains("争取上场"))
      }
      _ <- reject("startmatch", StartMatchMessage(write(reached, "invalid-start"), fixture,
        a.copy(lineup = a.lineup.copy(starters = a.lineup.starters.updated(1, a.lineup.starters.head))), b), 400)
      opened <- send[StartMatchMessage, WorldUpdate]("startmatch", StartMatchMessage(write(reached, "start"), fixture, a, b))
      ready <- correctStarters(opened)
      firstMove = AdvanceMatchMessage(write(ready, "first"), fixture)
      played <- send[AdvanceMatchMessage, WorldUpdate]("advancematch", firstMove)
      retry <- send[AdvanceMatchMessage, WorldUpdate]("advancematch", firstMove)
      _ <- IO(assert(retry == played))
      engineState <- hasEngineState(database)
      _ <- IO(assert(engineState, "GRF should persist a continuation state"))
      firstSnapshot <- send[GetWorldMessage, CareerSnapshot]("getworld", GetWorldMessage(world, Some(played.revision)))
      firstPlayback <- send[GetMatchPlaybackMessage, Vector[MatchFrame]]("getmatchplayback",
        GetMatchPlaybackMessage(world, fixture, 0, 45))
      _ <- IO {
        assert(firstPlayback.size == 541)
        assert(firstPlayback.forall(_.players.size == 22))
        assert(firstPlayback.map(_.ball.position).distinct.size > 1)
        assert(firstPlayback.forall(f => f.motion.exists(_.map(_.athleteId) == f.players.map(_.athleteId)) &&
          f.ball.height.isDefined && f.phase.isDefined && f.engineStep.isDefined &&
          f.control.exists(_.controller.forall(id => f.players.exists(_.athleteId == id)))))
        assert(firstPlayback.head.clock.minute == 0 && firstPlayback.head.clock.second.contains(0))
        assert(firstPlayback.last.clock.minute == 45 && firstPlayback.last.clock.second.contains(0))
      }
      _ <- reject("advancematch", firstMove.copy(matchId = MatchId("other")), 409)
      revisedWorld <- send[SaveTacticMessage, WorldUpdate]("savetactic", SaveTacticMessage(write(played, "revised-tactic"), revised))
      _ <- reject("changematchplan", ChangeMatchPlanMessage(write(revisedWorld, "grf-live-tactic"), fixture, home,
        a.copy(tacticVersion = 2)), 400)
      changedLineup = a.lineup.copy(starters = a.lineup.starters.updated(10, LineupAssignment("s10", substitute)), substitutes = Vector.empty)
      changed <- send[ChangeMatchPlanMessage, WorldUpdate]("changematchplan",
        ChangeMatchPlanMessage(write(revisedWorld, "substitute"), fixture, home, a.copy(lineup = changedLineup)))
      _ <- reject("changematchplan", ChangeMatchPlanMessage(write(changed, "illegal-return"), fixture, home, a), 400)
      _ <- verifyBreak(changed)
      finished <- send[AdvanceMatchMessage, WorldUpdate]("advancematch",
        AdvanceMatchMessage(write(changed, "second-half"), fixture))
      result <- send[GetMatchMessage, Match]("getmatch", GetMatchMessage(world, fixture, None))
      closedEngineState <- hasEngineState(database)
      _ <- IO(assert(!closedEngineState, "A finished match needs no continuation state"))
      laterPlayback <- send[GetMatchPlaybackMessage, Vector[MatchFrame]]("getmatchplayback",
        GetMatchPlaybackMessage(world, fixture, 45, 90))
      allPlayback <- send[GetMatchPlaybackMessage, Vector[MatchFrame]]("getmatchplayback",
        GetMatchPlaybackMessage(world, fixture, 0, 90))
      analysis <- send[GetMatchAnalysisMessage, Vector[MatchPlayerAnalysis]]("getmatchanalysis", analysisRequest)
      report <- send[GetMatchReportMessage, MatchReport]("getmatchreport", GetMatchReportMessage(world, fixture))
      table <- send[GetStandingsMessage, Vector[Standing]]("getstandings", GetStandingsMessage(world, season, None))
      history <- send[GetWorldHistoryMessage, CareerTimeline]("getworldhistory", GetWorldHistoryMessage(world, -1, 100))
      _ <- IO {
        assert(allPlayback == firstPlayback ++ laterPlayback)
        assert(report.players == analysis && report.possession.map(_.teamId) == Vector(home, away))
        assert(report.possession.forall(t => t.periods > 0 && t.steps >= t.periods && t.turnovers <= t.periods))
        assert(report.possession.map(_.steps).sum <= allPlayback.last.engineStep.get)
        assert(analysis.forall(p => p.passLosses.isDefined && p.interceptions.isDefined))
        assert(analysis.flatMap(_.interceptions).sum <= analysis.flatMap(_.passLosses).sum)
        assert(analysis.flatMap(_.passLosses).sum <= report.possession.map(_.turnovers).sum)
        val seconds = allPlayback.map(frame => frame.clock.minute * 60 + frame.clock.second.getOrElse(0))
        assert(seconds == (0 to 5400 by 5).toVector)
        val samples = allPlayback.flatMap(_.players.map(_.athleteId)).groupMapReduce(identity)(_ => 1)(_ + _)
        assert(analysis.size == 23 && analysis.map(_.athleteId).toSet == samples.keySet)
        val byPlayer = analysis.map(player => player.athleteId -> player).toMap
        assert(byPlayer(homeRoster.head.id).playedSeconds == 5400)
        assert(byPlayer(homeRoster(10).id).playedSeconds == 2700 && byPlayer(substitute).playedSeconds == 2700)
        assert(analysis.forall(player => player.heatmap.size == 6 && player.heatmap.forall(_.size == 10) &&
          player.heatmap.map(_.sum).sum == samples(player.athleteId)))
        assert(!byPlayer.contains(awayOff) && byPlayer(awayBench).playedSeconds == 5400)
        val fitness = history.frames.last.state.athletes.map(a => a.id -> a.condition.fitness).toMap
        assert(fitness(awayOff) == 80 && fitness(awayBench) == 68 && fitness(substitute) == 87)
        result.state match
          case MatchState.Finished(score, Some(detail)) =>
            assert(detail.clock.minute == 90)
            assert(detail.frames.head.homePlan == 0 && detail.frames.last.homePlan == 2)
            assert(detail.plans(2).tactic == tactic)
            assert(detail.substitutionsHome == 1 && detail.substitutionsAway == 0)
            assert(detail.appearances == byPlayer.keySet)
            assert(detail.contactTrackingComplete.contains(true))
            services.matches.DirectScoringRegression.verifyCounts(result, detail)
            assert(analysis.forall(p => p.keyPasses.isDefined && p.assists.isDefined &&
              p.assists.get <= p.keyPasses.get))
            assert(analysis.flatMap(_.assists).sum <= score.homeGoals + score.awayGoals)
            assert(laterPlayback.forall(_.players.exists(_.athleteId == substitute)))
            assert(detail.frames.map(_.clock.minute).distinct.size >= 90)
            assert(detail.frames.size < allPlayback.size)
            assert(detail.events.count(_.fact == HalfTime) == 1)
            assert(detail.events.last.fact == FullTime)
            assert(detail.shotTrackingComplete.contains(true), "Rebuild GRF with tools/build_grf_linux.sh to enable shot tracking")
            val keyframes = detail.frames.map(frame => (frame.clock.minute, frame.clock.second) -> frame).toMap
            assert(detail.events.exists(_.fact.isInstanceOf[Touch]))
            val passes = detail.events.collect { case Timed(_, pass: Pass, _) => pass }
            assert(passes.exists(_.intendedReceiver.isDefined))
            assert(analysis.forall(_.passing.isDefined))
            assert(analysis.flatMap(_.passing).map(_.attempts).sum == passes.size)
            analysis.foreach { player =>
              val stats = player.passing.get
              assert(stats.completed + stats.opponentControl + stats.returnedToPasser + stats.outOfPlay + stats.unresolved == stats.attempts)
              assert(stats.connections.map(_.count).sum == stats.completed)
              assert(stats.connections.forall(link => link.receiver != player.athleteId &&
                analysis.exists(p => p.athleteId == link.receiver && p.teamId == player.teamId)))
            }
            passes.foreach { pass =>
              assert(pass.touch.at.isDefined && pass.target.isEmpty)
              val team = analysis.find(_.athleteId == pass.touch.by).get.teamId
              assert(pass.intendedReceiver.forall(id => analysis.exists(p => p.athleteId == id && p.teamId == team)))
            }
            val shots = detail.events.collect { case Timed(clock, Shot(touch, target), step) =>
              val athlete = touch.by
              assert(touch.kind != TouchKind.Unknown && touch.at.isDefined && step.isDefined)
              val team = analysis.find(_.athleteId == athlete).get.teamId
              assert(target.isEmpty)
              val frame = keyframes((clock.minute, clock.second))
              val plan = detail.plans(if team == home then frame.homePlan else frame.awayPlan)
              assert(plan.teamId == team && plan.lineup.starters.exists(_.athleteId == athlete))
              (team, athlete)
            }
            assert(shots.nonEmpty)
            val shotsByPlayer = shots.groupMapReduce(identity)(_ => 1)(_ + _)
            val goals = detail.events.collect { case Timed(_, Goal(team, scorer), _) =>
              scorer.foreach {
                case GoalCredit.ScoredBy(id) => assert(analysis.exists(p => p.athleteId == id && p.teamId == team))
                case GoalCredit.OwnGoalBy(id) => assert(analysis.exists(p => p.athleteId == id && p.teamId != team))
              }
              team
            }
            assert(goals.count(_ == home) == score.homeGoals && goals.count(_ == away) == score.awayGoals)
            val credited = detail.events.collect { case Timed(_, Goal(_, Some(GoalCredit.ScoredBy(id))), _) => id }
            assert(analysis.forall(player => player.recordedGoals == credited.count(_ == player.athleteId) && player.recoveries.isDefined &&
              player.recordedShots.contains(shotsByPlayer.getOrElse((player.teamId, player.athleteId), 0))))
            val recoveries = detail.events.count(_.fact.isInstanceOf[Recovery])
            assert(analysis.flatMap(_.recoveries).sum == recoveries)
            assert(table.find(_.teamId == home).exists(row => row.played == 1 && row.goalsFor == score.homeGoals))
          case _ => throw new AssertionError("Match did not finish with replay details")
        assert(history.frames.map(_.revision) == (0L to finished.revision).toVector)
        assert(history.frames.last.state.conversations == past.state.conversations)
        assert(history.frames.find(_.revision == played.revision).contains(firstSnapshot))
        val firstDetail = firstSnapshot.state.matches.find(_.id == fixture).get.state match
          case MatchState.Playing(detail) => detail
          case _ => throw new AssertionError("Expected an active match after the first segment")
        assert(firstDetail.simulation.contains(MatchSimulation.Grf))
        val oldClock = Json.obj("minute" -> Json.fromInt(14), "sequence" -> Json.fromInt(1))
        assert(oldClock.as[MatchClock] == Right(MatchClock(14, 1)))
        val oldField = Json.obj(
          "players" -> firstDetail.frames.last.players.asJson,
          "ball" -> Json.obj("Loose" -> Json.obj("at" -> firstDetail.frames.last.ball.asJson)),
          "lastPossession" -> home.asJson,
          "regainedAt" -> 14.asJson
        )
        val oldDetail = firstDetail.asJson.mapObject(_.remove("simulation").remove("shotTrackingComplete")
          .remove("contactTrackingComplete").add("field", oldField))
        assert(oldDetail.as[DetailedMatch] == Right(firstDetail.copy(simulation = None, shotTrackingComplete = None,
          contactTrackingComplete = None)))
        assert(!firstDetail.asJson.asObject.exists(_.contains("field")))
        verifyTimeline(homeRoster.head.id)
        services.matches.TimelineRegression.verify(firstDetail.frames.head, home, homeRoster.head.id)
        services.matches.DirectScoringRegression.verify(firstDetail.frames.head)
        services.matches.PassingRegression.verify(firstDetail.frames.head)
        services.matches.PossessionRegression.verify(firstDetail.frames.head)
      }
      _ <- database.run(services.dressingroom.TacticalRegression.verify)
      _ <- verifyArchivedAnalysis(database, firstSnapshot, result)
      _ <- verifySecondSeason(finished, result, firstSnapshot, actions)
    yield ()

  private def verifyTimeline(player: AthleteId): Unit =
    val teamOnly = Json.obj("teamId" -> home.asJson)
    val withPlayer = teamOnly.mapObject(_.add("athleteId", player.asJson))
    val target = ShotTarget(100, 51, 1.2)
    val withTarget = withPlayer.mapObject(_.add("target", target.asJson))
    val legacy: Vector[(Json, TimelineFact)] = Vector(
      Json.obj("TeamGoal" -> teamOnly) -> Goal(home, None),
      Json.obj("Goal" -> withPlayer) -> Goal(home, Some(GoalCredit.ScoredBy(player))),
      Json.obj("Shot" -> withPlayer) -> Shot(Touch(player, None, TouchKind.Unverified), None),
      Json.obj("Shoot" -> withTarget) -> Shot(Touch(player, None, TouchKind.Unverified), Some(target))
    )
    legacy.foreach { (old, expected) =>
      assert(old.as[TimelineFact] == Right(expected))
      val clock = MatchClock(5, 1)
      assert(Json.obj("clock" -> clock.asJson, "action" -> old).as[Timed[TimelineFact]] == Right(Timed(clock, expected)))
      val current = expected.asJson
      assert(current.as[TimelineFact] == Right(expected))
      assert(current.asObject.exists(fields => !fields.contains("TeamGoal") && !fields.contains("Shoot")))
    }

  private def verifyArchivedAnalysis(database: Database, base: CareerSnapshot, finished: Match): IO[Unit] =
    val worldId = CareerId("archived-analysis")
    val detail = finished.state match
      case MatchState.Finished(_, Some(replay)) => replay
      case _ => throw new AssertionError("Expected a finished match for the analysis test")
    val scorer = detail.plans.head.lineup.starters.head.athleteId
    val goal = MatchResult(1, 0)
    val sample = detail.frames.head.copy(players = Vector(PlayerPosition(scorer, PitchPoint(-1, 100))))
    val replay = detail.copy(score = goal, simulation = None, shotTrackingComplete = None, contactTrackingComplete = None,
      frames = Vector(sample, sample.copy(clock = MatchClock(0, 1))),
      events = Vector(Timed(MatchClock(1, 0), Shot(Touch(scorer, None, TouchKind.Unverified), None)),
        Timed(MatchClock(1, 1), Goal(home, Some(GoalCredit.ScoredBy(scorer))))))
    val archived = finished.copy(id = MatchId("archived"), state = MatchState.Finished(goal, Some(replay)))
    val summary = finished.copy(id = MatchId("summary"), state = MatchState.Finished(goal, None))
    val grf = replay.copy(simulation = Some(MatchSimulation.Grf))
    val partial = finished.copy(id = MatchId("partial-shots"), state = MatchState.Finished(goal, Some(grf)))
    val scoreless = MatchResult(0, 0)
    val noShots = grf.copy(score = scoreless, events = Vector.empty)
    val untracked = finished.copy(id = MatchId("untracked-shots"), state = MatchState.Finished(scoreless, Some(noShots)))
    val tracked = finished.copy(id = MatchId("tracked-shots"), state = MatchState.Finished(scoreless,
      Some(noShots.copy(shotTrackingComplete = Some(true)))))
    val matches = Vector(archived, summary, partial, untracked, tracked)
    val snapshot = base.copy(revision = 0, state = base.state.copy(matches = matches), events = Vector.empty)
    database.run { connection =>
      for
        _ <- WorldFrameTable.append(connection, worldId, Vector(snapshot), "archive", "{}", WorldUpdate(worldId, 0, Vector.empty))
        archive <- GetMatchAnalysisMessage(worldId, archived.id).plan(connection)
        summaryOnly <- GetMatchAnalysisMessage(worldId, summary.id).plan(connection)
        partialStats <- GetMatchAnalysisMessage(worldId, partial.id).plan(connection)
        untrackedStats <- GetMatchAnalysisMessage(worldId, untracked.id).plan(connection)
        trackedStats <- GetMatchAnalysisMessage(worldId, tracked.id).plan(connection)
        _ <- IO {
          val stats = archive.toOption.flatMap(_.find(_.athleteId == scorer)).get
          assert(stats.recordedGoals == 1 && stats.recordedShots.contains(1) && stats.recoveries.isEmpty)
          assert(stats.assists.isEmpty && stats.keyPasses.isEmpty)
          assert(stats.passing.isEmpty)
          assert(stats.passLosses.isEmpty && stats.interceptions.isEmpty)
          assert(stats.heatmap(5)(0) == 1 && stats.heatmap.map(_.sum).sum == 1)
          assert(summaryOnly == Right(Vector.empty))
          assert(partialStats.toOption.get.flatMap(_.recordedShots) == Vector(1))
          assert(untrackedStats.toOption.get.forall(_.recordedShots.isEmpty))
          assert(trackedStats.toOption.get.forall(_.recordedShots.contains(0)))
        }
      yield ()
    }

  private def hasEngineState(database: Database): IO[Boolean] = database.run { connection => IO.blocking {
    Using.resource(connection.prepareStatement("""
      SELECT 1 FROM football_match_engine_state WHERE world_id = ? AND match_id = ? AND length(snapshot) > 0
      """)) { statement =>
      statement.setString(1, world.value)
      statement.setString(2, fixture.value)
      Using.resource(statement.executeQuery())(_.next())
    }
  }}

  private def verifyReplayStorage(database: Database, first: CareerSnapshot, finished: Match): IO[Unit] =
    val legacyWorld = CareerId("legacy-replay")
    val legacy = first.copy(revision = 0)
    val expected = finished.state match
      case MatchState.Finished(_, Some(detail)) => detail
      case _ => throw new AssertionError("Expected finished replay")
    database.run { connection =>
      for
        _ <- IO.blocking {
          Using.resource(connection.prepareStatement("""
            SELECT COUNT(*), SUM(json_array_length(events)), SUM(json_array_length(frames))
            FROM football_match_replay_chunks WHERE world_id = ?
            """)) { statement =>
            statement.setString(1, world.value)
            Using.resource(statement.executeQuery()) { rows =>
              assert(rows.next())
              assert(rows.getInt(1) == 3) // Two halves and one substitution.
              assert(rows.getInt(2) == expected.events.size && rows.getInt(3) == expected.frames.size)
            }
          }
          Using.resource(connection.prepareStatement("""
            SELECT payload FROM football_world_frames WHERE world_id = ? ORDER BY revision DESC LIMIT 1
            """)) { statement =>
            statement.setString(1, world.value)
            Using.resource(statement.executeQuery()) { rows =>
              assert(rows.next())
              val stored = decode[CareerSnapshot](rows.getString(1)).fold(throw _, identity)
              val storedMatch = stored.state.matches.find(_.id == finished.id).get
              assert(storedMatch.state == MatchState.Finished(expected.score,
                Some(expected.copy(events = Vector.empty, frames = Vector.empty))))
            }
          }
          Using.resource(connection.prepareStatement("""
            INSERT INTO football_world_frames(world_id, revision, world_second, world_nano, payload)
            VALUES (?, 0, ?, ?, ?)
            """)) { statement =>
            statement.setString(1, legacyWorld.value)
            statement.setLong(2, legacy.state.at.getEpochSecond)
            statement.setInt(3, legacy.state.at.getNano)
            statement.setString(4, legacy.asJson.noSpaces)
            statement.executeUpdate()
          }
        }
        before <- WorldFrameTable.latest(connection, legacyWorld)
        _ <- WorldFrameTable.append(connection, legacyWorld, Vector(legacy.copy(revision = 1)),
          "first-new-write", "{}", WorldUpdate(legacyWorld, 1, Vector.empty))
        history <- WorldFrameTable.history(connection, legacyWorld, -1, 10)
        _ <- IO {
          assert(before.contains(legacy))
          assert(history == Vector(legacy, legacy.copy(revision = 1)))
        }
      yield ()
    }

  private def roster(team: TeamId): Vector[Athlete] =
    (0 to 11).map { index =>
      val position = positions(index.min(10))
      Athlete(AthleteId(s"${team.value}-$index"), AthleteProfile(s"Player $index", Some(LocalDate.of(2000, 1, 1)),
        Some(Foot.Right), Vector(PositionProficiency(position, 90)), Set.empty), AthleteAttributes(75, 75, 75, 75, 75, 75),
        AthleteCondition(80, None))
    }.toVector

  private def selection(roster: Vector[Athlete]): MatchSelection =
    MatchSelection(tacticId, 1, Lineup(roster.take(11).zipWithIndex.map((player, index) => LineupAssignment(s"s$index", player.id)),
      Vector(roster.last.id)))
