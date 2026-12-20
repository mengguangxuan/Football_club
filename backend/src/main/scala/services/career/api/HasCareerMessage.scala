package services.career.api

import cats.effect.IO
import java.sql.Connection
import services.career.objects.CareerId
import services.career.tables.CareerTable.CareerTable
import services.career.tables.WorldFrameTable.WorldFrameTable
import services.system.api.APIMessage

final case class HasCareerMessage(accountId: String) extends APIMessage[Boolean]:
  def plan(connection: Connection): IO[Boolean] =
    val world = CareerId(accountId)
    CareerTable.get(connection, world).flatMap {
      case Some(_) => IO.pure(true)
      case None => WorldFrameTable.exists(connection, world)
    }
