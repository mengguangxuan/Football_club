package services.system

import services.competition.objects.{CompetitionSeason, PointsRule, SeasonId, Standing}
import cats.effect.IO
import io.circe.Json
import io.circe.syntax.*
import services.matches.objects.*
import services.career.api.*
import services.matches.api.*
import SmokeData.*
import services.career.objects.apiTypes.{WorldUpdate, WorldWrite}
import services.dressingroom.api.*
import services.squad.api.TransferAthleteMessage
import services.career.objects.{CareerEvent, CareerSnapshot}
import services.dressingroom.objects.{AthleteAction, AthleteActionKind, CoachConversation, ConversationSpeaker, PublicStatement, PublicStatementChannel, PublicStatementStance, RelationshipKind, RelationshipPerson, RivalryFocus}
import services.career.tables.WorldFrameTable.WorldFrameTable

private[system] final class SecondSeasonSmoke(database: Database, routes: SmokeRoutes):
  import routes.*

  def verify(played: GrfMatchSmoke.Played, actions: Vector[AthleteAction]): IO[Unit] =
    val GrfMatchSmoke.Played(finished, result, firstSnapshot, _) = played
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
      _ <- ReplayStorageRegression.verify(database, firstSnapshot, result)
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
