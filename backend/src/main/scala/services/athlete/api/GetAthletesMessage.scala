package services.athlete.api

import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}
import cats.effect.IO
import java.sql.Connection
import services.athlete.tables.AthleteVersionTable.AthleteVersionTable
import services.career.objects.CareerError
import services.athlete.objects.{Athlete, AthleteId}
import services.system.api.APIMessage
import services.timeline.objects.ReadAt

final case class GetAthletesMessage(at: ReadAt, ids: Set[AthleteId]) extends APIMessage[Either[CareerError, Vector[Athlete]]]:
  def plan(connection: Connection): IO[Either[CareerError, Vector[Athlete]]] =
    AthleteVersionTable.getManyAt(connection, at, ids).map(players =>
      Either.cond(players.map(_.id).toSet == ids, players, CareerError.Missing("Unknown athlete in this revision")))

object GetAthletesMessage:
  given Encoder[GetAthletesMessage] = deriveEncoder
  given Decoder[GetAthletesMessage] = deriveDecoder
