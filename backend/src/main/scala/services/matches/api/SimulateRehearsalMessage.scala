package services.matches.api

import cats.effect.IO
import java.sql.Connection
import services.athlete.objects.{AthleteAttributes, AthleteId}
import services.career.objects.CareerError
import services.matches.objects.MatchPlan
import services.matches.objects.apiTypes.PracticeReplay
import services.matches.utils.grf.GrfPractice
import services.system.api.APIMessage
import services.tactics.objects.apiTypes.{RehearsalSetup, Scene}
import services.timeline.objects.ReadAt

/** Internal read. No fixture, timeline event, report or resumable state is created. */
final case class SimulateRehearsalMessage(at: ReadAt, team: MatchPlan, abilities: Map[AthleteId, AthleteAttributes],
    scene: Scene, setup: RehearsalSetup) extends APIMessage[Either[CareerError, PracticeReplay]]:
  def plan(c: Connection): IO[Either[CareerError, PracticeReplay]] =
    IO.blocking(GrfPractice.run(at, team, abilities, scene, setup)).attempt.map(_.left.map { e =>
      System.err.println(s"GRF practice: ${e.getMessage}")
      CareerError.InvalidState("GRF 演练未完成，请检查演练引擎版本和站位后重试。")
    })
