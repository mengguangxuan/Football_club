package services.competition.api

import services.competition.objects.CompetitionSeason
import cats.effect.IO
import cats.data.EitherT
import services.timeline.api.TimelineWrite
import services.timeline.objects.{TimelineCommand, WriteStep}
import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}
import io.circe.syntax.*
import java.sql.Connection
import services.career.objects.{CareerError, CareerEvent}
import services.career.objects.apiTypes.WorldWrite

final case class AddSeasonMessage(
  write: WorldWrite,
  actor: String,
  season: CompetitionSeason
) extends TimelineWrite:
  protected def command = TimelineCommand.AddSeason
  protected def operationKey = season.asJson.mapObject(_.add("teams", season.teams.toVector.sortBy(_.value).asJson))
  protected def execute(c: Connection, step: WriteStep, seed: Long): EitherT[IO, CareerError, Vector[CareerEvent]] =
    EitherT(RegisterSeasonMessage(step, season).plan(c)).map(_ => Vector(CareerEvent.SeasonAdded(season.id)))

object AddSeasonMessage:
  given Encoder[AddSeasonMessage] = deriveEncoder
  given Decoder[AddSeasonMessage] = deriveDecoder
