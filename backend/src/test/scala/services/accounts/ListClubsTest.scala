package services.accounts

import io.circe.Json
import io.circe.parser.decode
import io.circe.syntax.*
import services.accounts.api.ListClubsMessage
import services.accounts.objects.AccountError
import services.accounts.objects.apiTypes.ClubOption
import services.accounts.routes.AccountRoutes
import services.system.api.NoRequestMessage

object ListClubsTest:
  def main(args: Array[String]): Unit = verify()

  def verify(): Unit =
    val message: NoRequestMessage[Either[AccountError, Vector[ClubOption]]] = ListClubsMessage()
    assert(ListClubsMessage().asJson == Json.obj())
    assert(decode[ListClubsMessage]("{}") == Right(message))
    assert(AccountRoutes.publicMessages.count(_.name == "listclubs") == 1)
