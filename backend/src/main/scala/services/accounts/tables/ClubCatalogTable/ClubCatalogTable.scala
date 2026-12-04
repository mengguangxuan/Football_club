package services.accounts.tables.ClubCatalogTable

import cats.effect.IO
import java.sql.Connection
import scala.util.Using
import services.accounts.objects.{ClubEntry, ClubLeague}
import services.football.objects.BoardAmbition

object ClubCatalogTable:
  private val listSql = "SELECT id, name, league, ambition FROM club_catalog ORDER BY league, display_order"

  def list(connection: Connection): IO[Vector[ClubEntry]] = IO.blocking {
    Using.resource(connection.createStatement()) { statement =>
      Using.resource(statement.executeQuery(listSql)) { rows =>
        val clubs = Vector.newBuilder[ClubEntry]
        while rows.next() do
          val league = ClubLeague.fromString(rows.getString("league")).fold(text => throw IllegalStateException(text), identity)
          val ambition = BoardAmbition.fromString(rows.getString("ambition")).fold(text => throw IllegalStateException(text), identity)
          clubs += ClubEntry(rows.getString("id"), rows.getString("name"), league, ambition)
        clubs.result()
      }
    }
  }
