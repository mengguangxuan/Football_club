package services.accounts.tables.SessionTable

import cats.effect.IO
import java.sql.Connection
import scala.util.Using

object SessionTable:
  private val insertSql = "INSERT INTO account_sessions(token_hash, account_id, expires_at) VALUES (?, ?, ?)"

  def insert(connection: Connection, hash: String, accountId: String, expiresAt: Long): IO[Unit] = IO.blocking {
    Using.resource(connection.prepareStatement(insertSql)) { statement =>
      statement.setString(1, hash)
      statement.setString(2, accountId)
      statement.setLong(3, expiresAt)
      statement.executeUpdate()
      ()
    }
  }

  private val resolveSql = "SELECT account_id FROM account_sessions WHERE token_hash = ? AND expires_at > ?"

  def resolve(connection: Connection, hash: String, now: Long): IO[Option[String]] = IO.blocking {
    Using.resource(connection.prepareStatement(resolveSql)) { statement =>
      statement.setString(1, hash)
      statement.setLong(2, now)
      Using.resource(statement.executeQuery())(rows => Option.when(rows.next())(rows.getString(1)))
    }
  }

  private val removeSql = "DELETE FROM account_sessions WHERE token_hash = ?"

  def remove(connection: Connection, hash: String): IO[Unit] = IO.blocking {
    Using.resource(connection.prepareStatement(removeSql)) { statement =>
      statement.setString(1, hash)
      statement.executeUpdate()
      ()
    }
  }
