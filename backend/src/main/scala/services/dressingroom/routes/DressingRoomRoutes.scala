package services.dressingroom.routes

import services.career.objects.apiTypes.WorldUpdate
import services.dressingroom.api.*
import services.dressingroom.objects.{CoachConversation, PlayerRequest, Relationship}
import services.system.api.{APIRoute, DeferredRoute}

object DressingRoomRoutes:
  val apiMessages: Vector[APIRoute] = Vector(
    APIRoute.atRevision(APIRoute[GetRelationshipsMessage, Vector[Relationship]]),
    APIRoute.atRevision(APIRoute[GetConversationsMessage, Vector[CoachConversation]]),
    APIRoute.atRevision(APIRoute[GetPlayerRequestsMessage, Vector[PlayerRequest]]),
    APIRoute[RespondToPlayerRequestMessage, WorldUpdate],
    APIRoute[RecordConversationMessage, WorldUpdate],
    DeferredRoute[TalkToPlayerMessage]
  )
