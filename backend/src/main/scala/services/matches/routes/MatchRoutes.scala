package services.matches.routes

import services.career.objects.apiTypes.WorldUpdate
import services.matches.api.*
import services.matches.objects.{Match, MatchFrame}
import services.matches.objects.apiTypes.{MatchPlayerAnalysis, MatchReport}
import services.system.api.APIRoute

object MatchRoutes:
  val apiMessages: Vector[APIRoute] = Vector(
    APIRoute[SaveTacticMessage, WorldUpdate],
    APIRoute[ScheduleMatchMessage, WorldUpdate],
    APIRoute[StartMatchMessage, WorldUpdate],
    APIRoute[ChangeMatchPlanMessage, WorldUpdate],
    APIRoute[AdvanceMatchMessage, WorldUpdate],
    APIRoute[ResolveMatchSummaryMessage, WorldUpdate],
    APIRoute[GetMatchMessage, Match],
    APIRoute[GetMatchPlaybackMessage, Vector[MatchFrame]],
    APIRoute[GetMatchReportMessage, MatchReport],
    APIRoute[GetMatchAnalysisMessage, Vector[MatchPlayerAnalysis]]
  )
