package services.athlete.routes

import services.athlete.api.*
import services.athlete.objects.Athlete
import services.athlete.objects.apiTypes.ConditionSample
import services.system.api.APIRoute

object AthleteRoutes:
  val apiMessages: Vector[APIRoute] = Vector(
    APIRoute.atRevision(APIRoute[GetAthletesMessage, Vector[Athlete]]),
    APIRoute.atRevision(APIRoute[GetConditionHistoryMessage, Vector[ConditionSample]])
  )
