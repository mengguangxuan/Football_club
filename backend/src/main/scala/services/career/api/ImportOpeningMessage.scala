package services.career.api

import cats.data.EitherT
import cats.effect.IO
import services.matches.api.ValidateFixturesMessage
import java.sql.Connection
import services.career.objects.{CareerError, ImportedOpening}
import services.career.tables.OpeningTable.OpeningTable
import services.career.utils.OpeningRules
import services.system.api.APIMessage

final case class ImportOpeningMessage(opening: ImportedOpening) extends APIMessage[Either[CareerError, Boolean]]:
  override def plan(connection: Connection): IO[Either[CareerError, Boolean]] =
    (for
      _ <- EitherT(OpeningRules.validateImport(connection, opening))
      _ <- EitherT(ValidateFixturesMessage(opening.setup.at, opening.season, opening.fixtures).plan(connection))
      inserted <- EitherT.liftF(OpeningTable.insert(connection, opening))
    yield inserted).value
