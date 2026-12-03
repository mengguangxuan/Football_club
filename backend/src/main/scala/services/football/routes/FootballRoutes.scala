package services.football.routes

import services.football.api.*
import services.football.objects.*
import services.football.objects.apiTypes.{CoachCommitmentView, WorldUpdate}
import services.system.api.APIRoute

object FootballRoutes:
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
    APIRoute[GetWorldMessage, WorldFrame],
    APIRoute[GetWorldAtTimeMessage, WorldFrame],
    APIRoute[GetWorldHistoryMessage, WorldTimeline],
    APIRoute[GetMatchMessage, Match],
    APIRoute[GetStandingsMessage, Vector[Standing]],
    APIRoute[GetCoachCommitmentsMessage, Vector[CoachCommitmentView]]
  )
