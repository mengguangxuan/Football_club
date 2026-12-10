package services.career.api

import cats.effect.IO
import java.sql.Connection
import services.career.objects.{CareerError, ImportedOpening}
import services.career.tables.OpeningTable.OpeningTable
import services.career.utils.OpeningRules
import services.system.api.APIMessage

final case class ImportOpeningMessage(opening: ImportedOpening) extends APIMessage[Either[CareerError, Boolean]]:
  override def plan(connection: Connection): IO[Either[CareerError, Boolean]] =
    OpeningRules.assemble(connection, opening).flatMap {
      case Left(error) => IO.pure(Left(error))
      case Right(_) => OpeningTable.insert(connection, opening).map(Right(_))
    }
