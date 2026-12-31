package services.system

import cats.effect.{IO, IOApp}
import services.matches.routes.MatchRoutes
import services.tactics.api.{GetTeamTacticsMessage, InitializeTacticsMessage}
import services.tactics.routes.TacticRoutes
import services.timeline.objects.ReadAt

object TacticServiceTest extends IOApp.Simple:
  def run: IO[Unit] = SmokeDatabase.empty { db =>
    val names = TacticRoutes.apiMessages.map(_.name)
    val query = GetTeamTacticsMessage(ReadAt(SmokeData.world, 0L, SmokeData.start), SmokeData.home)
    for
      _ <- IO {
        assert(names.sorted == Vector("findtriggerexample", "gettactic", "gettacticcapabilities", "gettactichistory", "getteamtactics",
          "previewboardsituation", "previewtactic", "previewtacticrehearsal", "savetactic", "translatecoachtactic"))
        assert(MatchRoutes.apiMessages.count(_.name == "previewmatchplan") == 1)
        assert(!MatchRoutes.apiMessages.exists(route => names.contains(route.name)))
        names.foreach(name => assert(Main.careerMessages.count(_.name == name) == 1))
      }
      _ <- db.initialize(InitializeTacticsMessage().plan)
      _ <- db.initialize(InitializeTacticsMessage().plan)
      result <- db.runTransaction(query.plan)
      _ <- IO(assert(result.contains(Vector.empty)))
    yield ()
  }
