package services.training.routes

import services.career.objects.apiTypes.WorldUpdate
import services.system.api.APIRoute
import services.training.api.ScheduleTrainingMessage

object TrainingRoutes:
  val apiMessages: Vector[APIRoute] = Vector(APIRoute[ScheduleTrainingMessage, WorldUpdate])
