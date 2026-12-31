package services.finance.tables.TransferLedgerTable

import cats.effect.IO
import io.circe.parser.decode
import io.circe.syntax.*
import java.sql.Connection
import scala.util.Using
import services.finance.objects.TransferPayment
import services.timeline.objects.ReadAt

private[finance] object TransferLedgerTable:
  private val listSql = """
    SELECT payload FROM transfer_ledger
    WHERE world_id=? AND revision<=? AND season=? ORDER BY revision DESC
    """
  def list(c: Connection, at: ReadAt, year: Int): IO[Vector[TransferPayment]] = IO.blocking {
    Using.resource(c.prepareStatement(listSql)) { st =>
      st.setString(1, at.worldId.value)
      st.setLong(2, at.revision)
      st.setInt(3, year)
      Using.resource(st.executeQuery()) { rs =>
        val rows = Vector.newBuilder[TransferPayment]
        while rs.next() do rows += decode[TransferPayment](rs.getString(1)).fold(throw _, identity)
        rows.result()
      }
    }
  }

  private val appendSql = """
    INSERT INTO transfer_ledger(world_id,revision,season,payload)
    VALUES(?,?,?,?)
    """
  def append(c: Connection, at: ReadAt, year: Int, payment: TransferPayment): IO[Unit] = IO.blocking {
    Using.resource(c.prepareStatement(appendSql)) { st =>
      st.setString(1, at.worldId.value)
      st.setLong(2, at.revision)
      st.setInt(3, year)
      st.setString(4, payment.asJson.noSpaces)
      require(st.executeUpdate() == 1)
    }
  }
