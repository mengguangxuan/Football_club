package services.tactics.routes

import services.career.objects.apiTypes.WorldUpdate
import services.system.api.{APIRoute, DeferredRoute}
import services.system.api.APIRoute.atRevision
import services.tactics.api.*
import services.tactics.objects.apiTypes.*
import services.tactics.objects.Tactic

object TacticRoutes:
  val apiMessages: Vector[APIRoute] = Vector(
    atRevision(APIRoute[GetTeamTacticsMessage, Vector[Tactic]]),
    atRevision(APIRoute[GetTacticMessage, Tactic]),
    atRevision(APIRoute[GetTacticCapabilitiesMessage, TacticCapabilities]),
    atRevision(APIRoute[PreviewTacticMessage, TacticPreview]),
    atRevision(APIRoute[PreviewBoardSituationMessage, SituationPreview]),
    DeferredRoute.read[TranslateCoachTacticMessage, TranslationResult],
    APIRoute[SaveTacticMessage, WorldUpdate]
  )
