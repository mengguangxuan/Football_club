package services.football.routes

import services.football.api.*
import services.football.objects.*
import services.football.objects.apiTypes.WorldUpdate
import services.system.api.APIRoute

object FootballRoutes:
  val signedInMessages: Vector[APIRoute] = Vector(APIRoute[StartImportedCareerMessage, Boolean])

  val apiMessages: Vector[APIRoute] = Vector(
    APIRoute[CreateWorldMessage, WorldUpdate],
    APIRoute[AddSeasonMessage, WorldUpdate],
    APIRoute[SaveTacticMessage, WorldUpdate],
    APIRoute[ScheduleMatchMessage, WorldUpdate],
    APIRoute[StartMatchMessage, WorldUpdate],
    APIRoute[ChangeMatchPlanMessage, WorldUpdate],
    APIRoute[AdvanceMatchMessage, WorldUpdate],
    APIRoute[ResolveMatchSummaryMessage, WorldUpdate],
    APIRoute[ScheduleTrainingMessage, WorldUpdate],
    APIRoute[AdvanceWorldMessage, WorldUpdate],
    APIRoute[TransferAthleteMessage, WorldUpdate],
    APIRoute[AppointCoachMessage, WorldUpdate],
    APIRoute[RecordConversationMessage, WorldUpdate],
    APIRoute[TalkToPlayerMessage, WorldUpdate],
    APIRoute[GetWorldMessage, CareerSnapshot],
    APIRoute[GetWorldAtTimeMessage, CareerSnapshot],
    APIRoute[GetWorldHistoryMessage, CareerTimeline],
    APIRoute[GetAthleteActionsMessage, Vector[AthleteAction]],
    APIRoute[GetMatchMessage, Match],
    APIRoute[GetMatchPlaybackMessage, Vector[MatchFrame]],
    APIRoute[GetStandingsMessage, Vector[Standing]]
  )
