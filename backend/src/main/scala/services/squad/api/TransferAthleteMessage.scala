package services.squad.api

import cats.effect.IO
import io.circe.{Decoder, Encoder, Json}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}
import io.circe.syntax.*
import java.sql.Connection
import services.career.objects.{CareerError, CareerEvent}
import services.athlete.objects.AthleteId
import services.squad.objects.{SquadMembership, TeamId}
import services.career.objects.apiTypes.{CareerChange, WorldUpdate, WorldWrite}
import services.squad.utils.SquadRules
import services.matches.api.HasPlayingMatchMessage
import services.timeline.objects.ReadAt
import services.career.tables.WorldFrameTable.WorldFrameTable
import services.system.api.APIMessage

final case class TransferAthleteMessage(
  write: WorldWrite,
  athleteId: AthleteId,
  teamId: TeamId
) extends APIMessage[Either[CareerError, WorldUpdate]]:
  override def plan(connection: Connection): IO[Either[CareerError, WorldUpdate]] =
    val request = Json.obj(getClass.getSimpleName -> this.asJson)
    WorldFrameTable.writeSteps(connection, write, request) { state =>
      HasPlayingMatchMessage(ReadAt(write.worldId, write.expectedRevision, state.at)).plan(connection).map { playing =>
        for
          _ <- Either.cond(state.athletes.exists(_.id == athleteId) && state.teams.exists(_.id == teamId), (),
            CareerError.InvalidInput("Unknown athlete or destination"))
          _ <- SquadRules.checkTransfer(state.squads.filter(_.athleteId == athleteId), teamId, state.at)
          _ <- Either.cond(!playing, (),
            CareerError.InvalidInput("Transfers require a calendar break"))
        yield
          val previous = state.squads.flatMap { m =>
            if m.athleteId != athleteId || !SquadRules.active(m.startsAt, m.endsAt, state.at) then Some(m)
            else Option.when(m.startsAt.isBefore(state.at))(m.copy(endsAt = Some(state.at)))
          }
          val next = state.copy(squads = previous :+ SquadMembership(athleteId, teamId, state.at, None))
          Vector(CareerChange(next, Vector(CareerEvent.AthleteTransferred(athleteId, teamId))))
      }
    }

object TransferAthleteMessage:
  given Encoder[TransferAthleteMessage] = deriveEncoder
  given Decoder[TransferAthleteMessage] = deriveDecoder
