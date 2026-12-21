package services.matches.api

import cats.effect.IO
import cats.data.EitherT
import io.circe.{Decoder, Encoder, Json}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}
import io.circe.syntax.*
import java.sql.Connection
import services.career.objects.{CareerError, CareerEvent}
import services.matches.objects.{MatchId, MatchSelection}
import services.squad.objects.TeamId
import services.career.objects.apiTypes.{CareerChange, WorldUpdate, WorldWrite}
import services.matches.utils.{FixtureRules, LineupRules}
import services.career.tables.WorldFrameTable.WorldFrameTable
import services.squad.api.GetSquadAtMessage
import services.system.api.APIMessage
import services.matches.tables.MatchVersionTable.MatchVersionTable
import services.timeline.objects.ReadAt

final case class ChangeMatchPlanMessage(
  write: WorldWrite,
  matchId: MatchId,
  teamId: TeamId,
  selection: MatchSelection
) extends APIMessage[Either[CareerError, WorldUpdate]]:
  override def plan(connection: Connection): IO[Either[CareerError, WorldUpdate]] =
    val request = Json.obj(getClass.getSimpleName -> this.asJson)
    WorldFrameTable.writeChanges(connection, write, request) { state =>
      val at = ReadAt(write.worldId, write.expectedRevision, state.at)
      (for
        fixture <- EitherT(GetMatchMessage(at, matchId).plan(connection))
        detail <- EitherT.fromEither[IO](FixtureRules.current(fixture))
        previous <- EitherT.fromOption[IO](detail.plans.findLast(_.teamId == teamId),
          CareerError.InvalidInput("Team does not play in this match"))
        roster <- EitherT.liftF(GetSquadAtMessage(state.squads, state.appointments, state.athletes, teamId, state.at).plan(connection))
        revised <- EitherT.fromEither[IO](LineupRules.change(fixture, detail, previous, state.tactics, selection, roster))
      yield Vector(CareerChange(state, Vector(CareerEvent.MatchChanged(matchId)))) -> revised).value
    } { (revision, fixture) =>
      MatchVersionTable.append(connection, write.worldId, revision, Vector(fixture))
    }

object ChangeMatchPlanMessage:
  given Encoder[ChangeMatchPlanMessage] = deriveEncoder
  given Decoder[ChangeMatchPlanMessage] = deriveDecoder
