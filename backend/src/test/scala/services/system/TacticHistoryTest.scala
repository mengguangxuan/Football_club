package services.system

import cats.effect.{IO, IOApp}
import cats.syntax.all.*
import io.circe.syntax.*
import services.career.api.CreateWorldMessage
import services.career.objects.{CareerError, CareerId}
import services.career.objects.apiTypes.WorldWrite
import services.system.api.APIMessage
import services.tactics.api.{GetTacticHistoryMessage, GetTeamTacticsMessage, SaveTacticMessage}
import services.tactics.objects.Tactic
import services.tactics.objects.apiTypes.{TacticHistoryPage, TacticVersionInfo}
import services.timeline.api.ResolveRevisionMessage
import SmokeData.*

object TacticHistoryTest extends IOApp.Simple:
  def run: IO[Unit] = SmokeDatabase.use { db =>
    def ok[A](message: APIMessage[Either[CareerError, A]]): IO[A] =
      db.runTransaction(message.plan).map(_.fold(error => throw new AssertionError(error.toString), identity))
    def save(revision: Long, candidate: Tactic) =
      ok(SaveTacticMessage(WorldWrite(world, revision, s"save-$revision"), world.value, home, proposalFor(candidate)))

    val other = CareerId("independent")
    for
      _ <- ok(CreateWorldMessage(world, "open", setup))
      _ <- ok(CreateWorldMessage(other, "open", setup))
      base <- ok(ResolveRevisionMessage(world))
      first <- ok(GetTeamTacticsMessage(base, home)).map(_.head)
      _ <- save(0, first.copy(version = 2))
      _ <- save(1, tactic)
      _ <- save(2, first.copy(version = 3, instructions = first.instructions.copy(defenseWidth = .85)))
      at <- ok(ResolveRevisionMessage(world))
      query = GetTacticHistoryMessage(at, home, first.id, 2)
      page <- ok(query)
      _ <- IO {
        assert(at.instant == base.instant && page.at == at)
        assert(page.entries == Vector(TacticVersionInfo(3, 3, Some(coach)), TacticVersionInfo(2, 1, Some(coach))))
        assert(page.nextBeforeVersion.contains(2))
        assert(query.asJson.as[GetTacticHistoryMessage].contains(query))
        assert(page.asJson.as[TacticHistoryPage].contains(page))
      }
      _ <- save(3, first.copy(version = 4))
      frozen <- ok(query)
      tail <- ok(query.copy(beforeVersion = page.nextBeforeVersion))
      exhausted <- ok(query.copy(beforeVersion = Some(1)))
      latest <- ok(ResolveRevisionMessage(world))
      full <- ok(query.copy(at = latest, limit = 100))
      independent <- ok(ResolveRevisionMessage(other))
      separate <- ok(query.copy(at = independent))
      missing <- db.runTransaction(query.copy(teamId = away).plan)
      _ <- IO {
        assert(frozen == page && tail.entries == Vector(TacticVersionInfo(1, 0, None)))
        assert(tail.nextBeforeVersion.isEmpty && exhausted == TacticHistoryPage(at, Vector.empty, None))
        assert(full.entries.map(_.version) == Vector(4, 3, 2, 1) && full.nextBeforeVersion.isEmpty)
        assert(separate.entries == tail.entries && separate.at == independent)
        assert(missing.left.exists(_.isInstanceOf[CareerError.Missing]))
      }
      _ <- List(query.copy(limit = 0), query.copy(limit = 101), query.copy(beforeVersion = Some(0))).traverse_ { bad =>
        db.runTransaction(bad.plan).map(result => assert(result.left.exists(_.isInstanceOf[CareerError.InvalidInput])))
      }
      unchanged <- ok(ResolveRevisionMessage(world))
      _ <- IO(assert(latest == unchanged && unchanged.revision == 4))
    yield ()
  }
