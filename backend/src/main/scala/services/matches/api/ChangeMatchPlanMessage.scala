package services.matches.api

import cats.effect.IO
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

final case class ChangeMatchPlanMessage(
  write: WorldWrite,
  matchId: MatchId,
  teamId: TeamId,
  selection: MatchSelection
) extends APIMessage[Either[CareerError, WorldUpdate]]:
  override def plan(connection: Connection): IO[Either[CareerError, WorldUpdate]] =
    val request = Json.obj(getClass.getSimpleName -> this.asJson)
    WorldFrameTable.writeSteps(connection, write, request) { state =>
      GetSquadAtMessage(state.squads, state.appointments, state.athletes, teamId, state.at).plan(connection).map { roster =>
        for
          fixture <- FixtureRules.find(state.matches, matchId)
          detail <- FixtureRules.current(fixture)
          previous <- detail.plans.findLast(_.teamId == teamId)
            .toRight(CareerError.InvalidInput("Team does not play in this match"))
          revised <- LineupRules.change(fixture, detail, previous, state.tactics, selection, roster)
        yield
          val updated = state.copy(matches = FixtureRules.replace(state.matches, revised))
          Vector(CareerChange(updated, Vector(CareerEvent.MatchChanged(matchId))))
      }
    }

object ChangeMatchPlanMessage:
  given Encoder[ChangeMatchPlanMessage] = deriveEncoder
  given Decoder[ChangeMatchPlanMessage] = deriveDecoder
