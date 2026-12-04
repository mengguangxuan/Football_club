package services.accounts.api

import cats.effect.IO
import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}
import java.sql.Connection
import services.accounts.objects.*
import services.accounts.tables.ClubCatalogTable.ClubCatalogTable
import services.system.api.APIMessage

final case class ListClubsMessage() extends APIMessage[Either[AccountError, Vector[ClubEntry]]]:
  override def plan(connection: Connection): IO[Either[AccountError, Vector[ClubEntry]]] =
    ClubCatalogTable.list(connection).map(Right(_))

object ListClubsMessage:
  given Encoder[ListClubsMessage] = deriveEncoder
  given Decoder[ListClubsMessage] = deriveDecoder
