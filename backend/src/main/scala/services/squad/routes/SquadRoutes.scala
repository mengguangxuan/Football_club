package services.squad.routes

import services.career.objects.apiTypes.WorldUpdate
import services.squad.objects.apiTypes.{SquadAt, SquadDepth}
import services.squad.objects.{Team, Coach, SquadMembership}
import services.squad.api.{GetMarketSquadsMessage, GetTeamsMessage, GetCoachesMessage, GetRegisteredSquadMessage, AppointCoachMessage, TransferAthleteMessage}
import services.system.api.APIRoute
import services.squad.api.GetSquadDepthMessage

object SquadRoutes:
  val apiMessages: Vector[APIRoute] = Vector(
    APIRoute.atRevision(APIRoute[GetTeamsMessage, Vector[Team]]),
    APIRoute.atRevision(APIRoute[GetMarketSquadsMessage, Vector[SquadMembership]]),
    APIRoute.atRevision(APIRoute[GetCoachesMessage, Vector[Coach]]),
    APIRoute.atRevision(APIRoute[GetRegisteredSquadMessage, SquadAt]),
    APIRoute.atRevision(APIRoute[GetSquadDepthMessage, SquadDepth]),
    APIRoute[TransferAthleteMessage, WorldUpdate],
    APIRoute[AppointCoachMessage, WorldUpdate]
  )
