package services.matches.api

import cats.effect.IO
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}
import io.circe.{Decoder, Encoder}
import java.sql.Connection
import services.career.objects.{CareerError, CareerId}
import services.matches.objects.*
import services.matches.objects.apiTypes.MatchReport
import services.matches.tables.MatchReportTable.MatchReportTable
import services.matches.utils.grf.GrfRequestBuilder
import services.system.api.APIMessage
import services.timeline.objects.ReadAt

final case class GetMatchReportMessage(worldId: CareerId, matchId: MatchId, revision: Option[Long] = None)
  extends APIMessage[Either[CareerError, MatchReport]]:
  override def plan(connection: Connection): IO[Either[CareerError, MatchReport]] =
    GetMatchMessage(worldId, matchId, revision).plan(connection).flatMap {
      case Left(error) => IO.pure(Left(error))
      case Right(game) => game.state match
        case MatchState.Finished(score, Some(detail)) =>
          MatchReportTable.read(connection, worldId, matchId, revision.getOrElse(Long.MaxValue)).map(_.flatMap {
            case Some(report) if report.score == score && report.teamIds == Vector(game.home, game.away) &&
                report.teamIds.zip(report.squads).forall { (team, squad) =>
                  detail.openingPlans.find(_.teamId == team).exists(plan =>
                    GrfRequestBuilder.roster(plan) == squad)
                } => Right(report)
            case Some(_) => Left(CareerError.InvalidState("GRF report score or registration mismatch"))
            case None => Left(CareerError.InvalidState("Missing official report"))
          })
        case MatchState.Finished(_, None) => IO.pure(Left(CareerError.InvalidState("Summary has no report")))
        case _ => IO.pure(Left(CareerError.InvalidState("Match is not finished")))
    }

object GetMatchReportMessage:
  def apply(at: ReadAt, matchId: MatchId): GetMatchReportMessage =
    GetMatchReportMessage(at.worldId, matchId, Some(at.revision))
  given Encoder[GetMatchReportMessage] = deriveEncoder
  given Decoder[GetMatchReportMessage] = deriveDecoder
