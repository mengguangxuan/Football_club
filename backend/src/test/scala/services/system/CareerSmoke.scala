package services.system

import services.competition.objects.{CompetitionSeason, PointsRule}
import cats.effect.IO
import io.circe.Json
import io.circe.syntax.*
import services.matches.objects.*
import services.career.api.*
import services.matches.api.*
import SmokeData.*
import services.career.objects.{CareerEvent, CareerSnapshot, CareerState}
import services.dressingroom.objects.{AthleteAction, AthleteActionKind, CoachConversation, ConversationSpeaker, RelationshipKind, RelationshipPerson}
import services.training.objects.{FoundationExercise, TrainingContent, TrainingId}
import services.career.objects.apiTypes.{WorldUpdate, WorldWrite}
import services.dressingroom.api.*
import services.training.api.ScheduleTrainingMessage
import services.squad.objects.Team

private[system] object CareerSmoke:
  def run(database: Database): IO[Unit] =
    val routes = new SmokeRoutes(database)
    for
      scheduled <- prepare(routes)
      before <- trainAndTalk(routes, scheduled)
      played <- new GrfMatchSmoke(database, routes).play(before.reached)
      _ <- MatchReportSmoke.verify(routes, before.past, played)
      _ <- new SecondSeasonSmoke(database, routes).verify(played, before.actions)
    yield ()

  private[system] def prepare(routes: SmokeRoutes): IO[WorldUpdate] =
    import routes.*
    for
      _ <- reject("createworld", CreateWorldMessage(world, "invalid-board", setup.copy(
        teams = Vector(Team(home, "Home", Some(board.copy(chairperson = " "))), Team(away, "Away")))), 400)
      initial <- send[CreateWorldMessage, WorldUpdate]("createworld", CreateWorldMessage(world, "create", setup))
      added <- send[AddSeasonMessage, WorldUpdate]("addseason", AddSeasonMessage(write(initial, "season"),
        CompetitionSeason(season, "League", start, start.plusSeconds(86400), Set(home, away), PointsRule(3, 1, 0))))
      saved <- send[SaveTacticMessage, WorldUpdate]("savetactic", SaveTacticMessage(write(added, "tactic"), tactic))
      scheduled <- send[ScheduleMatchMessage, WorldUpdate]("schedulematch",
        ScheduleMatchMessage(write(saved, "fixture"), fixture, season, home, away, kickoff))
      range = GetTeamFixturesMessage(world, home, kickoff, kickoff.plusSeconds(1))
      visible <- send[GetTeamFixturesMessage, Vector[Match]]("getteamfixtures", range)
      earlier <- send[GetTeamFixturesMessage, Vector[Match]]("getteamfixtures", range.copy(revision = Some(saved.revision)))
      excluded <- send[GetTeamFixturesMessage, Vector[Match]]("getteamfixtures", range.copy(from = start, until = kickoff))
      _ <- IO(assert(visible.map(_.id) == Vector(fixture) && earlier.isEmpty && excluded.isEmpty))
      _ <- reject("getteamfixtures", range.copy(until = kickoff), 400)
      _ <- reject("schedulematch", ScheduleMatchMessage(write(scheduled, "duplicate"), fixture, season, home, away, kickoff.plusSeconds(1)), 400)
      _ <- reject("schedulematch", ScheduleMatchMessage(write(scheduled, "collision"), MatchId("other"), season, away, home, kickoff), 400)
      analysisRequest = GetMatchReportMessage(world, fixture)
      _ <- reject("getmatchreport", analysisRequest, 409)
      _ <- reject("getmatchreport", analysisRequest.copy(matchId = MatchId("missing")), 404)
    yield scheduled

  private final case class BeforeKickoff(reached: WorldUpdate, past: CareerSnapshot, actions: Vector[AthleteAction])

  private def trainAndTalk(routes: SmokeRoutes, scheduled: WorldUpdate): IO[BeforeKickoff] =
    import routes.*
    val trainingId = TrainingId("recovery")
    val playerStatement = "Will I start?"
    val coachReply = "  I'll see how training goes.\nLet's talk after the session.  "
    for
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
    yield BeforeKickoff(reached, past, actions)
