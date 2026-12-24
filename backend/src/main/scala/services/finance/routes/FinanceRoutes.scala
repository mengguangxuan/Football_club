package services.finance.routes

import services.finance.api.GetClubFinancesMessage
import services.finance.objects.apiTypes.ClubFinances
import services.system.api.APIRoute

object FinanceRoutes:
  val apiMessages: Vector[APIRoute] = Vector(
    APIRoute.atRevision(APIRoute[GetClubFinancesMessage, ClubFinances])
  )
