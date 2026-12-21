package services.timeline.routes

import services.timeline.api.*
import services.career.objects.apiTypes.WorldUpdate
import services.timeline.objects.ReadAt
import services.timeline.objects.apiTypes.RevisionPage
import services.dressingroom.objects.AthleteAction
import services.system.api.APIRoute

object TimelineRoutes:
  val apiMessages: Vector[APIRoute] = Vector(
    APIRoute[AdvanceWorldMessage, WorldUpdate],
    APIRoute[ResolveRevisionMessage, ReadAt],
    APIRoute[GetRevisionPageMessage, RevisionPage],
    APIRoute[GetAthleteActionsMessage, Vector[AthleteAction]]
  )
