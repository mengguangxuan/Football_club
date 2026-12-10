package services.squad.routes

import services.career.objects.apiTypes.WorldUpdate
import services.squad.api.{AppointCoachMessage, TransferAthleteMessage}
import services.system.api.APIRoute

object SquadRoutes:
  val apiMessages: Vector[APIRoute] = Vector(
    APIRoute[TransferAthleteMessage, WorldUpdate],
    APIRoute[AppointCoachMessage, WorldUpdate]
  )
