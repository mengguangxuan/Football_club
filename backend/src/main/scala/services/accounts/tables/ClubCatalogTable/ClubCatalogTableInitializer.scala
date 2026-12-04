package services.accounts.tables.ClubCatalogTable

import cats.effect.IO
import io.circe.parser.decode
import java.nio.charset.StandardCharsets.UTF_8
import java.sql.Connection
import scala.util.Using
import services.accounts.objects.{ClubEntry, ClubLeague}
import services.football.objects.BoardAmbition

object ClubCatalogTableInitializer:
  private val initializeSql = """
    CREATE TABLE IF NOT EXISTS club_catalog (
      id TEXT PRIMARY KEY, name TEXT NOT NULL, league TEXT NOT NULL,
      ambition TEXT NOT NULL, display_order INTEGER NOT NULL
    )
    """
  private val seedSql = """
    INSERT INTO club_catalog (id, name, league, ambition, display_order)
    VALUES (?, ?, ?, ?, ?) ON CONFLICT(id) DO NOTHING
    """

  def initialize(connection: Connection): IO[Unit] = IO.blocking {
    Using.resource(connection.createStatement())(_.executeUpdate(initializeSql))
    val clubs = Using.resource(getClass.getResourceAsStream("/club-catalog.json")) { input =>
      decode[Vector[ClubEntry]](new String(input.readAllBytes(), UTF_8)).fold(error => throw error, identity)
    }
    Using.resource(connection.prepareStatement(seedSql)) { statement =>
      clubs.zipWithIndex.foreach { (club, index) =>
        statement.setString(1, club.id)
        statement.setString(2, club.name)
        statement.setString(3, ClubLeague.toString(club.league))
        statement.setString(4, BoardAmbition.toString(club.ambition))
        statement.setInt(5, index)
        statement.addBatch()
      }
      statement.executeBatch()
      ()
    }
  }
