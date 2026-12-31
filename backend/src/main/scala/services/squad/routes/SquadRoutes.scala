package services.squad.routes

import services.career.objects.apiTypes.WorldUpdate
import services.squad.objects.apiTypes.{RotationPlayer, SquadAt, SquadDepth}
import services.squad.objects.{Team, Coach, SquadMembership}
import services.squad.api.*
import services.system.api.APIRoute

object SquadRoutes:
  val apiMessages: Vector[APIRoute] = Vector(
    APIRoute.atRevision(APIRoute[GetTeamsMessage, Vector[Team]]),
    APIRoute.atRevision(APIRoute[GetMarketSquadsMessage, Vector[SquadMembership]]),
    APIRoute.atRevision(APIRoute[GetCoachesMessage, Vector[Coach]]),
    APIRoute.atRevision(APIRoute[GetRegisteredSquadMessage, SquadAt]),
    APIRoute.atRevision(APIRoute[GetSquadDepthMessage, SquadDepth]),
    APIRoute.atRevision(APIRoute[GetAthleteClubHistoryMessage, Vector[SquadMembership]]),
    APIRoute.atRevision(APIRoute[GetRotationOverviewMessage, Vector[RotationPlayer]]),
    APIRoute[TransferAthleteMessage, WorldUpdate],
    APIRoute[AppointCoachMessage, WorldUpdate]
  )
