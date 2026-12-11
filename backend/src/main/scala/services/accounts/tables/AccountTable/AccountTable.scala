package services.accounts.tables.AccountTable

import cats.effect.IO
import java.sql.{Connection, ResultSet}
import scala.util.Using
import services.accounts.objects.{Account, AccountCredentials}

object AccountTable:
  private val insertSql = "INSERT INTO accounts (id, username, salt, password_hash) VALUES (?, ?, ?, ?) ON CONFLICT(username) DO NOTHING"

  private[accounts] def insert(connection: Connection, credentials: AccountCredentials): IO[Boolean] = IO.blocking {
    Using.resource(connection.prepareStatement(insertSql)) { statement =>
      statement.setString(1, credentials.account.id)
      statement.setString(2, credentials.account.username)
      statement.setString(3, credentials.salt)
      statement.setString(4, credentials.hash)
      statement.executeUpdate() == 1
    }
  }

  private val findByUsernameSql = "SELECT id, username, club_id, salt, password_hash FROM accounts WHERE username = ?"

  private[accounts] def findByUsername(connection: Connection, username: String): IO[Option[AccountCredentials]] = IO.blocking {
    Using.resource(connection.prepareStatement(findByUsernameSql)) { statement =>
      statement.setString(1, username)
      Using.resource(statement.executeQuery()) { rows =>
        Option.when(rows.next())(AccountCredentials(read(rows), rows.getString("salt"), rows.getString("password_hash")))
      }
    }
  }

  private val findSql = "SELECT id, username, club_id FROM accounts WHERE id = ?"

  def find(connection: Connection, id: String): IO[Option[Account]] = IO.blocking {
    Using.resource(connection.prepareStatement(findSql)) { statement =>
      statement.setString(1, id)
      Using.resource(statement.executeQuery())(rows => Option.when(rows.next())(read(rows)))
    }
  }

  private val selectClubSql = "UPDATE accounts SET club_id = ? WHERE id = ? AND club_id IS ?"

  def selectClub(connection: Connection, id: String, clubId: String, previousClub: Option[String]): IO[Boolean] = IO.blocking {
    Using.resource(connection.prepareStatement(selectClubSql)) { statement =>
      statement.setString(1, clubId)
      statement.setString(2, id)
      statement.setString(3, previousClub.orNull)
      statement.executeUpdate() == 1
    }
  }

  private def read(rows: ResultSet): Account =
    Account(rows.getString("id"), rows.getString("username"), Option(rows.getString("club_id")))
