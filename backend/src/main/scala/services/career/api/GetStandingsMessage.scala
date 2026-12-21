package services.career.api

import services.competition.objects.{SeasonId, Standing}
import cats.effect.IO
import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}
import java.sql.Connection
import services.career.objects.{CareerError, CareerId}
import services.competition.api.CalculateStandingsMessage
import services.matches.objects.MatchState
import services.matches.objects.apiTypes.SeasonResult
import services.system.api.APIMessage

final case class GetStandingsMessage(worldId: CareerId, seasonId: SeasonId, revision: Option[Long]) extends APIMessage[Either[CareerError, Vector[Standing]]]:
  override def plan(connection: Connection): IO[Either[CareerError, Vector[Standing]]] =
    GetWorldMessage(worldId, revision).plan(connection).flatMap {
      case Left(error) => IO.pure(Left(error))
      case Right(frame) => frame.state.seasons.find(_.id == seasonId) match
        case None => IO.pure(Left(CareerError.Missing("Season not found")))
        case Some(season) =>
          val results = frame.state.matches.collect {
            case services.matches.objects.Match(id, `seasonId`, home, away, _, MatchState.Finished(score, _)) =>
              SeasonResult(id, home, away, score)
          }
          CalculateStandingsMessage(season, results).plan(connection).map(Right(_))
    }

object GetStandingsMessage:
  given Encoder[GetStandingsMessage] = deriveEncoder
  given Decoder[GetStandingsMessage] = deriveDecoder
