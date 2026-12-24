package services.finance.routes

import services.finance.api.GetClubFinancesMessage
import services.finance.objects.apiTypes.ClubFinances
import services.system.api.APIRoute
import services.system.api.DeferredRoute
import services.finance.api.{RequestBudgetMessage, NegotiateTransferMessage}

object FinanceRoutes:
  val apiMessages: Vector[APIRoute] = Vector(
    DeferredRoute[RequestBudgetMessage],
    DeferredRoute[NegotiateTransferMessage],
    APIRoute.atRevision(APIRoute[GetClubFinancesMessage, ClubFinances])
  )
