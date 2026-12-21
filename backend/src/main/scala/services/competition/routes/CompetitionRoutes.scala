package services.competition.routes

import services.competition.api.*
import services.career.objects.apiTypes.WorldUpdate
import services.competition.objects.{Standing, CompetitionSeason}
import services.system.api.APIRoute

object CompetitionRoutes:
  val apiMessages: Vector[APIRoute] = Vector(
    APIRoute[AddSeasonMessage, WorldUpdate],
    APIRoute.atRevision(APIRoute[GetSeasonsMessage, Vector[CompetitionSeason]]),
    APIRoute.atRevision(APIRoute[GetSeasonMessage, CompetitionSeason]),
    APIRoute.atRevision(APIRoute[GetStandingsMessage, Vector[Standing]])
  )
