package services.dressingroom.routes

import services.career.objects.apiTypes.WorldUpdate
import services.dressingroom.api.{GetRelationshipsMessage, GetConversationsMessage, RecordConversationMessage, TalkToPlayerMessage}
import services.dressingroom.objects.{CoachConversation, Relationship}
import services.system.api.{APIRoute, DeferredRoute}

object DressingRoomRoutes:
  val apiMessages: Vector[APIRoute] = Vector(
    APIRoute.atRevision(APIRoute[GetRelationshipsMessage, Vector[Relationship]]),
    APIRoute.atRevision(APIRoute[GetConversationsMessage, Vector[CoachConversation]]),
    APIRoute[RecordConversationMessage, WorldUpdate],
    DeferredRoute[TalkToPlayerMessage]
  )
