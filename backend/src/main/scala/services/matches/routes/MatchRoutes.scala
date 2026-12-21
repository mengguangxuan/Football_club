package services.matches.routes

import cats.effect.IO
import io.circe.Json
import io.circe.parser.parse
import services.career.api.GetWorldRevisionMessage
import services.career.objects.{CareerError, CareerId}
import services.career.objects.apiTypes.WorldUpdate
import services.matches.api.*
import services.matches.objects.*
import services.matches.objects.apiTypes.MatchReport
import services.system.api.APIRoute

object MatchRoutes:
  private def atRevision(route: APIRoute): APIRoute = route.copy(run = (body, connection) =>
    val request = for
      json <- parse(body)
      world <- json.hcursor.get[CareerId]("worldId")
      revision <- json.hcursor.get[Option[Long]]("revision")
    yield (json, world, revision)
    request match
      case Left(_) => route.run(body, connection)
      case Right((json, world, revision)) =>
        GetWorldRevisionMessage(world, revision).plan(connection).flatMap {
          case Left(CareerError.InvalidState(message)) => IO.pure(Left(409 -> APIRoute.errorBody("InvalidState", message)))
          case Left(_) => IO.pure(Left(404 -> APIRoute.errorBody("Missing", "World frame not found")))
          case Right(value) => route.run(json.mapObject(_.add("revision", Json.fromLong(value))).noSpaces, connection)
        }
  )

  val apiMessages: Vector[APIRoute] = Vector(
    APIRoute[SaveTacticMessage, WorldUpdate],
    APIRoute[ScheduleMatchMessage, WorldUpdate],
    APIRoute[StartMatchMessage, WorldUpdate],
    APIRoute[ChangeMatchPlanMessage, WorldUpdate],
    APIRoute[AdvanceMatchMessage, WorldUpdate],
    APIRoute[ResolveMatchSummaryMessage, WorldUpdate],
    atRevision(APIRoute[GetTeamFixturesMessage, Vector[Match]]),
    atRevision(APIRoute[GetMatchMessage, Match]),
    APIRoute[GetMatchPlaybackMessage, Vector[MatchFrame]],
    atRevision(APIRoute[GetMatchReportMessage, MatchReport])
  )
