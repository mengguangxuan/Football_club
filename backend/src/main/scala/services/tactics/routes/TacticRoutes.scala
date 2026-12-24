package services.tactics.routes

import services.career.objects.apiTypes.WorldUpdate
import services.system.api.APIRoute
import services.system.api.APIRoute.atRevision
import services.tactics.api.{GetTacticMessage, GetTeamTacticsMessage, SaveTacticMessage}
import services.tactics.objects.Tactic

object TacticRoutes:
  val apiMessages: Vector[APIRoute] = Vector(
    atRevision(APIRoute[GetTeamTacticsMessage, Vector[Tactic]]),
    atRevision(APIRoute[GetTacticMessage, Tactic]),
    APIRoute[SaveTacticMessage, WorldUpdate]
  )
