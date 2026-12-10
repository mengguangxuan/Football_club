package services.accounts.routes

import io.circe.Json
import services.accounts.api.*
import services.accounts.objects.*
import services.accounts.objects.apiTypes.{AccountSession, ClubOption}
import services.system.api.APIRoute

object AccountRoutes:
  val publicMessages: Vector[APIRoute] = Vector(
    APIRoute.withErrors[RegisterMessage, AccountSession, AccountError](failure),
    APIRoute.withErrors[LoginMessage, AccountSession, AccountError](failure),
    APIRoute.withErrors[ListClubsMessage, Vector[ClubOption], AccountError](failure)
  )

  val signedInMessages: Vector[APIRoute] = Vector(
    APIRoute.withErrors[GetAccountMessage, Account, AccountError](failure),
    APIRoute.withErrors[ChooseClubMessage, Account, AccountError](failure),
    APIRoute.withErrors[LogoutMessage, Boolean, AccountError](failure)
  )

  private def failure(error: AccountError): (Int, Json) = error match
    case AccountError.InvalidInput(text) => 400 -> APIRoute.errorBody("InvalidInput", text)
    case AccountError.Unauthorized(text) => 401 -> APIRoute.errorBody("Unauthorized", text)
    case AccountError.Conflict(text) => 409 -> APIRoute.errorBody("Conflict", text)
