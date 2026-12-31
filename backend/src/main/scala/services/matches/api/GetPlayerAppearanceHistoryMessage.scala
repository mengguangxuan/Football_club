package services.matches.api

import cats.data.EitherT
import cats.effect.IO
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}
import io.circe.{Decoder, Encoder}
import java.sql.Connection
import java.time.Instant
import services.athlete.objects.AthleteId
import services.career.objects.CareerError
import services.matches.objects.apiTypes.AppearanceGame
import services.matches.tables.MatchVersionTable.MatchVersionTable
import services.squad.api.{GetAthleteClubHistoryMessage, GetRegisteredCoachMessage}
import services.squad.objects.TeamId
import services.system.api.APIMessage
import services.timeline.objects.ReadAt

final case class GetPlayerAppearanceHistoryMessage(at: ReadAt, teamId: TeamId, ids: Set[AthleteId],
    from: Instant, until: Instant) extends APIMessage[Either[CareerError, Vector[AppearanceGame]]]:
  def plan(c: Connection): IO[Either[CareerError, Vector[AppearanceGame]]] =
    (for
      _ <- EitherT(GetRegisteredCoachMessage(at, teamId, at.instant).plan(c))
      history <- EitherT(GetAthleteClubHistoryMessage(at, ids, from, until).plan(c))
      periods = history.filter(_.teamId == teamId)
      games <- EitherT.liftF(MatchVersionTable.registrations(c, at, teamId, from, until))
    yield games.map { (id, kickoff, opponent, registered) =>
      val selected = registered.map(_.filter(p => ids(p.athleteId)))
      val active = periods.iterator.filter(p => !p.startsAt.isAfter(kickoff) && p.endsAt.forall(_.isAfter(kickoff)))
      // Frozen registration is direct evidence, even for a later move at the same calendar instant.
      val members = active.map(_.athleteId).toSet ++ selected.toVector.flatten.map(_.athleteId)
      AppearanceGame(id, kickoff, opponent, members, selected)
    }).value

object GetPlayerAppearanceHistoryMessage:
  given Encoder[GetPlayerAppearanceHistoryMessage] = deriveEncoder
  given Decoder[GetPlayerAppearanceHistoryMessage] = deriveDecoder
