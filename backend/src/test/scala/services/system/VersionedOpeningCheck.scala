package services.system

import cats.effect.{ExitCode, IO, IOApp}
import cats.syntax.all.*
import io.circe.parser.decode
import java.nio.file.{Files, Path}
import services.athlete.api.GetAthletesMessage
import services.career.api.CreateVersionedCareerMessage
import services.career.objects.{CareerId, ImportedOpening}
import services.career.objects.apiTypes.WorldWrite
import services.squad.api.GetRegisteredSquadMessage
import services.matches.api.GetTeamTacticsMessage
import services.timeline.api.ResolveRevisionMessage

/** Check the roster portion of a generated opening without writing to the user's database. */
object VersionedOpeningCheck extends IOApp:
  def run(args: List[String]): IO[ExitCode] = args match
    case file :: Nil =>
      for
        input <- IO.blocking(Files.readString(Path.of(file)))
        opening <- IO.fromEither(decode[ImportedOpening](input))
        setup = opening.setup
        id = CareerId("opening-check")
        command = CreateVersionedCareerMessage(WorldWrite(id, -1, "start"), id.value, setup)
        _ <- SmokeDatabase.empty { db =>
          for
            _ <- db.initialize(VersionedStore.initialize)
            saved <- db.runTransaction(command.plan)
            _ <- IO(assert(saved.exists(_.revision == 0), saved))
            retry <- db.runTransaction(command.plan)
            _ <- IO(assert(retry == saved))
            at <- db.runTransaction(ResolveRevisionMessage(id).plan).map(_.toOption.get)
            players <- db.runTransaction(GetAthletesMessage(at, setup.athletes.map(_.id).toSet).plan)
            _ <- IO(assert(players.exists(_.map(p => p.id -> p).toMap == setup.athletes.map(p => p.id -> p).toMap)))
            _ <- setup.teams.traverse_ { team =>
              val expected = setup.squads.filter(m => m.teamId == team.id && !m.startsAt.isAfter(at.instant)
                && m.endsAt.forall(_.isAfter(at.instant))).map(_.athleteId).toSet
              db.run(GetTeamTacticsMessage(at, team.id).plan).map(tactics => assert(tactics.size == 1 && tactics.head.version == 1)) *>
              db.runTransaction(GetRegisteredSquadMessage(at, team.id, at.instant).plan).map { response =>
                assert(response.exists(s => s.members == expected && s.available.subsetOf(s.members)))
              }
            }
            _ <- IO.println(s"Verified ${setup.teams.size} teams and ${setup.athletes.size} athletes at revision zero")
          yield ()
        }
      yield ExitCode.Success
    case _ => IO.raiseError(new IllegalArgumentException("Expected the path to an opening JSON file"))
