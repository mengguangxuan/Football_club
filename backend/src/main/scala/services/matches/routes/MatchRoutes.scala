package services.matches.routes

import services.system.api.APIRoute.atRevision
import services.career.objects.apiTypes.WorldUpdate
import services.matches.api.*
import services.matches.objects.*
import services.matches.objects.apiTypes.{MatchReport, Player}
import services.system.api.APIRoute

object MatchRoutes:
  val apiMessages: Vector[APIRoute] = Vector(
    atRevision(APIRoute[GetTeamTacticsMessage, Vector[Tactic]]),
    atRevision(APIRoute[GetTacticMessage, Tactic]),
    APIRoute[SaveTacticMessage, WorldUpdate],
    APIRoute[ScheduleMatchMessage, WorldUpdate],
    APIRoute[StartMatchMessage, WorldUpdate],
    APIRoute[ChangeMatchPlanMessage, WorldUpdate],
    APIRoute[AdvanceMatchMessage, WorldUpdate],
    APIRoute[ResolveMatchSummaryMessage, WorldUpdate],
    atRevision(APIRoute[GetTeamFixturesMessage, Vector[Match]]),
    atRevision(APIRoute[GetMatchMessage, Match]),
    atRevision(APIRoute[GetMatchPlayersMessage, Vector[Player]]),
    APIRoute[GetMatchPlaybackMessage, Vector[MatchFrame]],
    atRevision(APIRoute[GetMatchReportMessage, MatchReport])
  )
