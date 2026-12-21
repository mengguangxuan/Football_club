package services.career.api

import cats.data.EitherT
import cats.effect.IO
import cats.syntax.all.*
import io.circe.Json
import java.sql.Connection
import services.athlete.api.CalculateMatchFatigueMessage
import services.athlete.objects.Athlete
import services.career.objects.{CareerError, CareerEvent, CareerState}
import services.career.objects.apiTypes.{CareerChange, WorldUpdate}
import services.career.tables.WorldFrameTable.WorldFrameTable
import services.dressingroom.api.{PrepareTeamRelationshipsMessage, ReviewMatchParticipationMessage}
import services.matches.api.{AdvanceMatchMessage, ChangeMatchPlanMessage, GetMatchMessage, MatchWrite, ResolveMatchSummaryMessage, StartMatchMessage}
import services.matches.objects.{Match, MatchState, Tactic}
import services.squad.api.GetSquadAtMessage
import services.squad.objects.TeamId
import services.squad.objects.apiTypes.SquadAt
import services.system.api.APIMessage
import services.timeline.objects.ReadAt

/** HTTP transaction only. The match calculation sees just the two teams, never the world frame. */
final case class WriteMatchFrameMessage(action: MatchWrite, request: Json)
    extends APIMessage[Either[CareerError, WorldUpdate]]:
  import WriteMatchFrameMessage.*

  def plan(c: Connection): IO[Either[CareerError, WorldUpdate]] =
    val write = action.write
    WorldFrameTable.writeSteps(c, write, request) { state =>
      val at = ReadAt(write.worldId, write.expectedRevision, state.at)
      (for
        game <- EitherT(GetMatchMessage(at, action.matchId).plan(c))
        teams = action match
          case _: AdvanceMatchMessage => Vector.empty
          case edit: ChangeMatchPlanMessage => Vector(edit.teamId)
          case _ => Vector(game.home, game.away)
        squads <- EitherT.liftF(teams.traverse { team =>
          GetSquadAtMessage(state.squads, state.appointments, state.athletes, team, state.at).plan(c).map(team -> _)
        })
        available = squads.flatMap(_._2.available).toSet
        athletes = action match
          case _: StartMatchMessage | _: ResolveMatchSummaryMessage => state.athletes.filter(a => available(a.id))
          case _ => Vector.empty
        tactics = action match
          case start: StartMatchMessage => Vector(start.home, start.away)
          case edit: ChangeMatchPlanMessage => Vector(edit.selection)
          case _ => Vector.empty
        selected = tactics.flatMap(sel => state.tactics.find(t => t.id == sel.tacticId && t.version == sel.tacticVersion))
        input = Input(at, at.revision + 1, state.seed, game, squads.toMap, athletes, selected)
        result <- EitherT(action.forFrame(input).plan(c))
        change <- action match
          case _: AdvanceMatchMessage => review(c, state, at, result.fixture)
          case _ => EitherT.rightT[IO, CareerError](CareerChange(state, Vector.empty))
      yield Vector(change.copy(events = result.event +: change.events))).value
    }

  private def review(c: Connection, state: CareerState, at: ReadAt, game: Match): EitherT[IO, CareerError, CareerChange] =
    for
      prepared <- EitherT.liftF[IO, CareerError, CareerState](
        PrepareTeamRelationshipsMessage(state, Vector(game.home, game.away)).plan(c))
      athletes <- game.state match
        case MatchState.Finished(_, Some(detail)) =>
          EitherT(CalculateMatchFatigueMessage(prepared.athletes, detail.appearances).plan(c))
        case _ => EitherT.rightT[IO, CareerError](prepared.athletes)
      change <- EitherT.liftF(ReviewMatchParticipationMessage(state, prepared.copy(athletes = athletes), game, at).plan(c))
    yield change

object WriteMatchFrameMessage:
  final case class Input private[career] (at: ReadAt, revision: Long, seed: Long, fixture: Match, squads: Map[TeamId, SquadAt],
      athletes: Vector[Athlete], tactics: Vector[Tactic])
  final case class Result(fixture: Match, event: CareerEvent)
