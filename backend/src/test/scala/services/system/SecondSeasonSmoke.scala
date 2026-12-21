package services.system

import services.competition.objects.{CompetitionSeason, PointsRule, SeasonId, Standing}
import cats.effect.IO
import io.circe.Json
import io.circe.syntax.*
import services.matches.objects.*
import services.competition.api.AddSeasonMessage
import services.matches.api.*
import SmokeData.*
import services.timeline.api.{AdvanceWorldMessage, ResolveRevisionMessage, GetAthleteActionsMessage}
import services.timeline.objects.ReadAt
import services.career.objects.apiTypes.{WorldUpdate, WorldWrite}
import services.dressingroom.api.*
import services.squad.api.TransferAthleteMessage
import services.career.objects.CareerEvent
import services.dressingroom.objects.{AthleteAction, AthleteActionKind, PublicStatement, PublicStatementChannel, PublicStatementStance, RelationshipKind, RelationshipPerson, RivalryFocus}
import services.timeline.api.{BeginOperationMessage, ReserveRevisionMessage, AppendEventsMessage, FinishOperationMessage}
import services.timeline.objects.{Operation, TimelineCommand}

private[system] final class SecondSeasonSmoke(database: Database, routes: SmokeRoutes):
  import routes.*

  def verify(played: GrfMatchSmoke.Played, actions: Vector[AthleteAction]): IO[Unit] =
    val GrfMatchSmoke.Played(finished, result, firstSnapshot) = played
    val secondSeason = SeasonId("second-season")
    val secondKickoff = start.plusSeconds(172800)
    val summaryId = MatchId("summary-fixture")
    for
      _ <- reject("resolverevision", ResolveRevisionMessage(world, time = Some(secondKickoff)), 400)
      next <- send[AddSeasonMessage, WorldUpdate]("addseason", AddSeasonMessage(write(finished, "second-season"), world.value,
        CompetitionSeason(secondSeason, "Second season", secondKickoff, secondKickoff.plusSeconds(86400),
          Set(home, away), PointsRule(3, 1, 0))))
      reachedNext <- send[AdvanceWorldMessage, WorldUpdate]("advanceworld",
        AdvanceWorldMessage(write(next, "second-season-opening"), world.value, secondKickoff))
      transferred <- send[TransferAthleteMessage, WorldUpdate]("transferathlete",
        TransferAthleteMessage(write(reachedNext, "transfer"), world.value, homeRoster.head.id, away))
      oldMatch <- send[GetMatchMessage, Match]("getmatch", GetMatchMessage(world, fixture, None))
      newTable <- read[Vector[Standing]]("getstandings", "seasonId" -> secondSeason.asJson)
      _ <- IO {
        assert(oldMatch == result)
        assert(newTable.forall(_.played == 0))
      }
      _ <- ReplayStorageRegression.verify(database, result)
      snapshot <- send[ResolveRevisionMessage, ReadAt]("resolverevision", ResolveRevisionMessage(world, Some(transferred.revision)))
      statement = PublicStatement(PublicStatementChannel.SocialMedia, PublicStatementStance.Apology,
        "  我应该先和队友沟通。\n对此我向大家道歉。  ", Some(RelationshipPerson.Player(homeRoster(5).id)), Some(fixture))
      spoken = AthleteAction(homeRoster(6).id, home, snapshot.instant, AthleteActionKind.SpeakPublicly(statement), None)
      actionEvents = Vector(CareerEvent.AthleteActed(spoken), CareerEvent.AthleteActed(actions.head))
      nextRevision = snapshot.revision + 1
      recorded <- database.runTransaction { c =>
        (for
          op <- cats.data.EitherT(BeginOperationMessage(write(transferred, "public-smoke"), world.value,
            TimelineCommand.RecordConversation, statement.asJson).plan(c))
          pending = op.asInstanceOf[Operation.Pending]
          step <- cats.data.EitherT(ReserveRevisionMessage(pending, snapshot.instant).plan(c))
          _ <- cats.data.EitherT(AppendEventsMessage(step, actionEvents).plan(c))
          saved <- cats.data.EitherT(FinishOperationMessage(pending).plan(c))
        yield saved).value
      }
      _ <- IO(assert(recorded.exists(_.revision == nextRevision)))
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
        ScheduleMatchMessage(WorldWrite(world, nextRevision, "schedule-summary"), world.value, summaryId, secondSeason, home, away, secondKickoff))
      resolve = ResolveMatchSummaryMessage(write(scheduled, "resolve-summary"), world.value, summaryId)
      update <- send[ResolveMatchSummaryMessage, WorldUpdate]("resolvematchsummary", resolve)
      retry <- send[ResolveMatchSummaryMessage, WorldUpdate]("resolvematchsummary", resolve)
      summary <- send[GetMatchMessage, Match]("getmatch", GetMatchMessage(world, summaryId, None))
      _ <- reject("resolvematchsummary", ResolveMatchSummaryMessage(write(update, "resolve-again"), world.value, summaryId), 409)
    yield
      assert(retry == update && update.events == Vector(CareerEvent.MatchFinished(summaryId)))
      summary.state match
        case MatchState.Finished(_, None) => ()
        case _ => throw new AssertionError("Expected a finished match without replay details")
