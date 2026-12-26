package services.system

import services.tactics.api.SaveTacticMessage
import services.competition.objects.{CompetitionSeason, PointsRule}
import cats.effect.IO
import io.circe.Json
import io.circe.syntax.*
import services.matches.objects.*
import services.career.api.CreateWorldMessage
import services.competition.api.AddSeasonMessage
import services.matches.api.*
import SmokeData.*
import services.timeline.api.{AdvanceWorldMessage, ResolveRevisionMessage, GetAthleteActionsMessage}
import services.timeline.objects.ReadAt
import services.career.objects.CareerEvent
import services.athlete.objects.Athlete
import services.timeline.api.GetRevisionPageMessage
import services.timeline.objects.apiTypes.RevisionPage
import services.dressingroom.objects.Relationship
import services.training.objects.{TrainingSession, TrainingState}
import services.dressingroom.objects.{AthleteAction, AthleteActionKind, CoachConversation, ConversationSpeaker, RelationshipKind, RelationshipPerson}
import services.training.objects.{FoundationExercise, TrainingContent, TrainingId}
import services.career.objects.apiTypes.WorldUpdate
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
      added <- send[AddSeasonMessage, WorldUpdate]("addseason", AddSeasonMessage(write(initial, "season"), world.value,
        CompetitionSeason(season, "League", start, start.plusSeconds(86400), Set(home, away), PointsRule(3, 1, 0))))
      saved <- send[SaveTacticMessage, WorldUpdate]("savetactic", SaveTacticMessage(write(added, "tactic"), world.value, home, SmokeData.proposalFor(tactic)))
      scheduled <- send[ScheduleMatchMessage, WorldUpdate]("schedulematch",
        ScheduleMatchMessage(write(saved, "fixture"), world.value, fixture, season, home, away, kickoff))
      range = GetTeamFixturesMessage(world, home, kickoff, kickoff.plusSeconds(1))
      visible <- send[GetTeamFixturesMessage, Vector[Match]]("getteamfixtures", range)
      earlier <- send[GetTeamFixturesMessage, Vector[Match]]("getteamfixtures", range.copy(revision = Some(saved.revision)))
      excluded <- send[GetTeamFixturesMessage, Vector[Match]]("getteamfixtures", range.copy(from = start, until = kickoff))
      _ <- IO(assert(visible.map(_.id) == Vector(fixture) && earlier.isEmpty && excluded.isEmpty))
      _ <- reject("getteamfixtures", range.copy(until = kickoff), 400)
      _ <- reject("schedulematch", ScheduleMatchMessage(write(scheduled, "duplicate"), world.value, fixture, season, home, away, kickoff.plusSeconds(1)), 400)
      _ <- reject("schedulematch", ScheduleMatchMessage(write(scheduled, "collision"), world.value, MatchId("other"), season, away, home, kickoff), 400)
      analysisRequest = GetMatchReportMessage(world, fixture)
      _ <- reject("getmatchreport", analysisRequest, 409)
      _ <- reject("getmatchreport", analysisRequest.copy(matchId = MatchId("missing")), 404)
    yield scheduled

  private final case class BeforeKickoff(reached: WorldUpdate, past: ReadAt, actions: Vector[AthleteAction])

  private def trainAndTalk(routes: SmokeRoutes, scheduled: WorldUpdate): IO[BeforeKickoff] =
    import routes.*
    val trainingId = TrainingId("recovery")
    val playerStatement = "Will I start?"
    val coachReply = "  I'll see how training goes.\nLet's talk after the session.  "
    for
      trained <- send[ScheduleTrainingMessage, WorldUpdate]("scheduletraining",
        ScheduleTrainingMessage(write(scheduled, "training"), world.value, trainingId, home, start.plusSeconds(60),
          start.plusSeconds(1800), TrainingContent.Foundation(FoundationExercise.Recovery), Set(substitute, homeRoster(5).id, homeRoster(6).id)))
      _ <- reject("advanceworld", AdvanceWorldMessage(write(scheduled, "stale"), world.value, kickoff), 409)
      recorded <- send[RecordConversationMessage, WorldUpdate]("recordconversation",
        RecordConversationMessage(write(trained, "conversation"), world.value, home, homeRoster.head.id, playerStatement, coachReply))
      question = TalkToPlayerMessage(write(recorded, "coach-chat"), world.value, home, homeRoster.head.id, "  下一场首发你准备好了吗？  ")
      _ <- reject("talktoplayer", question.copy(athleteId = awayRoster.head.id), 400)
      chatted <- send[TalkToPlayerMessage, WorldUpdate]("talktoplayer", question)
      duplicate <- send[TalkToPlayerMessage, WorldUpdate]("talktoplayer", question)
      afterChat <- send[ResolveRevisionMessage, ReadAt]("resolverevision", ResolveRevisionMessage(world))
      _ <- IO(assert(afterChat.instant == start.plusSeconds(180) && afterChat.revision == chatted.revision))
      reached <- send[AdvanceWorldMessage, WorldUpdate]("advanceworld", AdvanceWorldMessage(write(chatted, "calendar"), world.value, kickoff))
      past <- send[ResolveRevisionMessage, ReadAt]("resolverevision", ResolveRevisionMessage(world, time = Some(start.plusSeconds(1800))))
      teamField = "teamId" -> home.asJson
      revision = "revision" -> past.revision.asJson
      conversations <- read[Vector[CoachConversation]]("getconversations", teamField, revision)
      relationships <- read[Vector[Relationship]]("getrelationships", teamField, revision)
      players <- read[Vector[Athlete]]("getathletes", "ids" -> homeRoster.map(_.id).asJson, revision)
      sessions <- read[Vector[TrainingSession]]("gettrainingsessions", teamField, revision)
      earlier <- read[Vector[TrainingSession]]("gettrainingsessions", teamField, "revision" -> trained.revision.asJson)
      page <- send[GetRevisionPageMessage, RevisionPage]("getrevisionpage", GetRevisionPageMessage(world, past.revision - 1, 1))
      actions <- send[GetAthleteActionsMessage, Vector[AthleteAction]]("getathleteactions", GetAthleteActionsMessage(world, home))
      awayActions <- send[GetAthleteActionsMessage, Vector[AthleteAction]]("getathleteactions", GetAthleteActionsMessage(world, away))
      _ <- IO {
        assert(reached.revision == chatted.revision + 2)
        assert(chatted == duplicate && conversations.size == 2)
        assert(earlier.head.state == TrainingState.Scheduled && sessions.head.state.isInstanceOf[TrainingState.Completed])
        assert(Team(away, "Away").asJson.hcursor.downField("board").failed)
        assert(players.find(_.id == substitute).exists(_.condition.fitness == 94))
        assert(players.find(_.id == homeRoster(5).id).exists(_.condition.fitness == 67))
        assert(relationships.exists(r => r.from == RelationshipPerson.Player(homeRoster(5).id) &&
          r.to == RelationshipPerson.Player(homeRoster(6).id) && r.kind.isInstanceOf[RelationshipKind.Rivalry]))
        assert(actions == Vector(AthleteAction(homeRoster(5).id, home, start.plusSeconds(930),
          AthleteActionKind.LeaveTrainingEarly(trainingId), Some(RelationshipPerson.Player(homeRoster(6).id)))))
        assert(awayActions.isEmpty && page.entries.head.events.contains(CareerEvent.AthleteActed(actions.head)))
        val conversation = conversations.head
        assert(conversation.playerStatement == playerStatement && conversation.coachReply == coachReply)
        assert(conversation.coach.coachId == coach && conversation.at == start)
        val legacy = conversation.asJson.mapObject(_.remove("initiatedBy").add("commitment", Json.Null)
          .add("priorMatchIds", Json.arr()))
        assert(legacy.as[CoachConversation] == Right(conversation))
        val initiated = conversations.last
        assert(initiated.initiatedBy.contains(ConversationSpeaker.Coach))
        assert(initiated.coachReply == question.message && initiated.playerStatement.nonEmpty)
        assert(initiated.aiGenerated.isDefined && (initiated.aiGenerated.contains(true) || initiated.playerStatement.contains("争取上场")))
      }
    yield BeforeKickoff(reached, past, actions)
