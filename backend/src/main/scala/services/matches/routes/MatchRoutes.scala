package services.matches.routes

import services.system.api.APIRoute.atRevision
import services.career.objects.apiTypes.WorldUpdate
import services.matches.api.*
import services.matches.objects.*
import services.matches.objects.apiTypes.{LineupRecommendation, MatchPlanPreview, MatchPlanUse, MatchReport, Player}
import services.system.api.APIRoute

object MatchRoutes:
  val apiMessages: Vector[APIRoute] = Vector(
    APIRoute[ScheduleMatchMessage, WorldUpdate],
    atRevision(APIRoute[PreviewMatchPlanMessage, MatchPlanPreview]),
    atRevision(APIRoute[RecommendLineupMessage, LineupRecommendation]),
    APIRoute[StartMatchMessage, WorldUpdate],
    APIRoute[ChangeMatchPlanMessage, WorldUpdate],
    APIRoute[AdvanceMatchMessage, WorldUpdate],
    APIRoute[ResolveMatchSummaryMessage, WorldUpdate],
    atRevision(APIRoute[GetTeamFixturesMessage, Vector[Match]]),
    atRevision(APIRoute[FindMatchPlanUsesMessage, Vector[MatchPlanUse]]),
    atRevision(APIRoute[GetMatchMessage, Match]),
    atRevision(APIRoute[GetMatchPlayersMessage, Vector[Player]]),
    APIRoute[GetMatchPlaybackMessage, Vector[MatchFrame]],
    atRevision(APIRoute[GetMatchReportMessage, MatchReport])
  )
