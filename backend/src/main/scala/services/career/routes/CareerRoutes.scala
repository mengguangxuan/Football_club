package services.career.routes

import services.career.api.*
import services.career.objects.apiTypes.WorldUpdate
import services.system.api.APIRoute

object CareerRoutes:
  val signedInMessages: Vector[APIRoute] = Vector(APIRoute[StartImportedCareerMessage, Boolean])

  val apiMessages: Vector[APIRoute] = Vector(
    APIRoute[CreateWorldMessage, WorldUpdate]
  )
