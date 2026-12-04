package services.football.api

import cats.effect.IO
import java.sql.Connection
import services.football.objects.{CareerError, ImportedOpening}
import services.football.tables.OpeningTable.OpeningTable
import services.football.utils.OpeningRules
import services.system.api.APIMessage

final case class ImportOpeningMessage(opening: ImportedOpening) extends APIMessage[Either[CareerError, Boolean]]:
  override def plan(connection: Connection): IO[Either[CareerError, Boolean]] =
    OpeningRules.assemble(opening) match
      case Left(error) => IO.pure(Left(error))
      case Right(_) => OpeningTable.insert(connection, opening).map(Right(_))
