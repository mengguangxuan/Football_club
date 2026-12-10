package services.accounts.api

import cats.effect.IO
import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}
import java.sql.Connection
import services.accounts.objects.*
import services.accounts.objects.apiTypes.ClubOption
import services.accounts.tables.ClubCatalogTable.ClubCatalogTable
import services.career.tables.OpeningTable.OpeningTable
import services.squad.objects.TeamId
import services.system.api.APIMessage

final case class ListClubsMessage() extends APIMessage[Either[AccountError, Vector[ClubOption]]]:
  override def plan(connection: Connection): IO[Either[AccountError, Vector[ClubOption]]] =
    for
      clubs <- ClubCatalogTable.list(connection)
      opening <- OpeningTable.latestPremierLeague(connection)
    yield Right(clubs.map { club =>
      val available = club.league == ClubLeague.PremierLeague &&
        opening.exists(_.season.teams.contains(TeamId(club.id)))
      ClubOption(club.id, club.name, club.league, club.ambition, available)
    })

object ListClubsMessage:
  given Encoder[ListClubsMessage] = deriveEncoder
  given Decoder[ListClubsMessage] = deriveDecoder
