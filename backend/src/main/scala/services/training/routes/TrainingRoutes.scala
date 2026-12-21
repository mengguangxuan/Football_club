package services.training.routes

import services.career.objects.apiTypes.WorldUpdate
import services.system.api.APIRoute
import services.training.api.{GetTrainingSessionsMessage, ScheduleTrainingMessage}
import services.training.objects.TrainingSession

object TrainingRoutes:
  val apiMessages: Vector[APIRoute] = Vector(
    APIRoute.atRevision(APIRoute[GetTrainingSessionsMessage, Vector[TrainingSession]]),
    APIRoute[ScheduleTrainingMessage, WorldUpdate])
