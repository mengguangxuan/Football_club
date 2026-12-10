package services.dressingroom.routes

import services.career.objects.apiTypes.WorldUpdate
import services.dressingroom.api.{GetAthleteActionsMessage, RecordConversationMessage, TalkToPlayerMessage}
import services.dressingroom.objects.AthleteAction
import services.system.api.APIRoute

object DressingRoomRoutes:
  val apiMessages: Vector[APIRoute] = Vector(
    APIRoute[RecordConversationMessage, WorldUpdate],
    APIRoute[TalkToPlayerMessage, WorldUpdate],
    APIRoute[GetAthleteActionsMessage, Vector[AthleteAction]]
  )
