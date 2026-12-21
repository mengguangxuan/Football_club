package services.career.routes

import services.competition.objects.Standing
import services.career.api.*
import services.career.objects.{CareerSnapshot, CareerTimeline}
import services.career.objects.apiTypes.WorldUpdate
import services.system.api.APIRoute

object CareerRoutes:
  val signedInMessages: Vector[APIRoute] = Vector(APIRoute[StartImportedCareerMessage, Boolean])

  val apiMessages: Vector[APIRoute] = Vector(
    APIRoute[CreateWorldMessage, WorldUpdate],
    APIRoute[AddSeasonMessage, WorldUpdate],
    APIRoute[AdvanceWorldMessage, WorldUpdate],
    APIRoute[GetWorldMessage, CareerSnapshot],
    APIRoute[GetWorldAtTimeMessage, CareerSnapshot],
    APIRoute[GetWorldHistoryMessage, CareerTimeline],
    APIRoute[GetStandingsMessage, Vector[Standing]]
  )
