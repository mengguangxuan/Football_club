package services.career.api

import cats.effect.IO
import java.sql.Connection
import services.career.objects.{Career, CareerError, CareerId}
import services.career.tables.CareerTable.CareerTable
import services.system.api.APIMessage

final case class GetCareerMessage(worldId: CareerId, actor: String) extends APIMessage[Either[CareerError, Career]]:
  def plan(connection: Connection): IO[Either[CareerError, Career]] =
    CareerTable.get(connection, worldId).map(_.filter(_.ownerId == actor).toRight(CareerError.Missing("Career not found")))
