package services.squad.routes

import services.career.objects.apiTypes.WorldUpdate
import services.squad.objects.apiTypes.SquadAt
import services.squad.objects.{Team, Coach, SquadMembership}
import services.squad.api.{GetMarketSquadsMessage, GetTeamsMessage, GetCoachesMessage, GetRegisteredSquadMessage, AppointCoachMessage, TransferAthleteMessage}
import services.system.api.APIRoute

object SquadRoutes:
  val apiMessages: Vector[APIRoute] = Vector(
    APIRoute.atRevision(APIRoute[GetTeamsMessage, Vector[Team]]),
    APIRoute.atRevision(APIRoute[GetMarketSquadsMessage, Vector[SquadMembership]]),
    APIRoute.atRevision(APIRoute[GetCoachesMessage, Vector[Coach]]),
    APIRoute.atRevision(APIRoute[GetRegisteredSquadMessage, SquadAt]),
    APIRoute[TransferAthleteMessage, WorldUpdate],
    APIRoute[AppointCoachMessage, WorldUpdate]
  )
