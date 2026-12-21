package services.matches.api

import cats.effect.IO
import io.circe.{Decoder, Encoder, Json}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}
import io.circe.syntax.*
import java.sql.Connection
import services.career.objects.{CareerError, CareerEvent}
import services.matches.objects.{MatchId, MatchSelection, MatchState, PlanApplied, Timed}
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
          correcting = detail.manager.forall(_.build.isEmpty) && detail.clock.minute == 0 && detail.clock.second.getOrElse(0) == 0 && detail.plans.size == 2
          clock = if correcting then previous.effectiveAt else detail.clock.copy(sequence = detail.clock.sequence + 1)
          dismissed = detail.manager.toVector.flatMap(_.dismissed).toSet
          locked = previous.lineup.starters.filter(s => dismissed(s.athleteId))
            .map(s => previous.tactic.formation.slots.indexWhere(_.id == s.slotId)).toSet
          next <- LineupRules.validatePlan(state.tactics, teamId, clock, selection, roster, locked)
          isHome = teamId == fixture.home
          used = if isHome then detail.substitutionsHome else detail.substitutionsAway
          change <- LineupRules.substitutions(matchId, detail, previous, next, correcting, used)
        yield
          val revised =
            if correcting then
              // Older clients may omit original starters when correcting the bench.
              val selected = LineupRules.players(next.lineup).toSet
              val bench = next.lineup.substitutes ++ LineupRules.players(previous.lineup).filterNot(selected.contains)
              val corrected = next.copy(lineup = next.lineup.copy(substitutes = bench))
              detail.copy(plans = detail.plans.updated(detail.plans.indexWhere(_.teamId == teamId), corrected),
                appearances = Set.empty)
            else if detail.manager.isDefined then
              val progress = detail.manager.get
              val others = progress.pending.filterNot(_.teamId == teamId)
              val pending = if next.lineup == previous.lineup && next.tactic == previous.tactic then others else others :+ next
              detail.copy(manager = Some(progress.copy(pending = pending)))
            else
              val instructions = Timed(clock, PlanApplied(teamId, detail.plans.size))
              val events =
                if change.incoming.isEmpty then detail.events :+ instructions
                else detail.events ++ Vector(Timed(clock, change), instructions)
              detail.copy(clock = clock, plans = detail.plans :+ next,
                substitutionsHome = if isHome then used + change.incoming.size else detail.substitutionsHome,
                substitutionsAway = if isHome then detail.substitutionsAway else used + change.incoming.size, events = events)
          val updated = state.copy(matches = FixtureRules.replace(state.matches, fixture.copy(state = MatchState.Playing(revised))))
          Vector(CareerChange(updated, Vector(CareerEvent.MatchChanged(matchId))))
      }
    }

object ChangeMatchPlanMessage:
  given Encoder[ChangeMatchPlanMessage] = deriveEncoder
  given Decoder[ChangeMatchPlanMessage] = deriveDecoder
