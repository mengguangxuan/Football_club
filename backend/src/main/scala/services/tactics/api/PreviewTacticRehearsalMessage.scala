package services.tactics.api

import cats.effect.IO
import io.circe.{Decoder, Encoder}
import io.circe.generic.semiauto.{deriveDecoder, deriveEncoder}
import java.sql.Connection
import services.career.objects.CareerError
import services.matches.api.SimulateRehearsalMessage
import services.matches.objects.{Lineup, MatchPlan}
import services.squad.objects.TeamId
import services.system.api.DeferredQuery
import services.tactics.objects.apiTypes.*
import services.tactics.utils.{BoardContext, BoardRules, Rehearsal}
import services.timeline.objects.ReadAt

final case class PreviewTacticRehearsalMessage(at: ReadAt, teamId: TeamId, board: Board, scene: Scene,
    setup: RehearsalSetup) extends DeferredQuery[CareerError, TacticRehearsal]:
  def plan(c: Connection): IO[Either[CareerError, IO[Either[CareerError,TacticRehearsal]]]] =
    BoardContext.load(c, at, teamId, board).map(_.flatMap { ctx =>
      for
        _ <- BoardRules.checkScene(board, scene)
        physical <- Rehearsal.startScene(board, scene, setup)
      yield
        val team = MatchPlan(teamId, None, ctx.ready.candidate, Lineup(board.assignments, Vector.empty))
        val abilities = ctx.people.map(p => p.id -> p.attributes).toMap
        val initial = ctx.evaluate(physical)
        val job = SimulateRehearsalMessage(at, team, abilities, physical, setup).plan(c)
        job.map(_.map(TacticRehearsal(initial, _)))
    })

object PreviewTacticRehearsalMessage:
  given Encoder[PreviewTacticRehearsalMessage] = deriveEncoder
  given Decoder[PreviewTacticRehearsalMessage] = deriveDecoder
