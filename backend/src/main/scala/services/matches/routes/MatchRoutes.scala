package services.matches.routes

import services.career.objects.apiTypes.WorldUpdate
import services.matches.api.*
import services.matches.objects.*
import services.matches.objects.apiTypes.*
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
    APIRoute[GetPassOutcomesMessage, Vector[PassOutcome]],
    APIRoute[GetScoringRelationsMessage, ScoringRelations],
    APIRoute[GetPossessionsMessage, Vector[TeamPossession]],
    APIRoute[GetTurnoversMessage, Vector[TurnoverImpact]],
    APIRoute[GetPlayerMovementMessage, Vector[PlayerTracking]],
    APIRoute[GetPassingNetworkMessage, Vector[PlayerDistribution]],
    APIRoute[GetTeamMatchStatsMessage, Vector[TeamAnalysis]],
    APIRoute[GetPlayerMatchStatsMessage, Vector[MatchPlayerAnalysis]],
    APIRoute[GetMatchReportMessage, MatchReport],
    APIRoute[GetMatchAnalysisMessage, Vector[MatchPlayerAnalysis]]
  )
