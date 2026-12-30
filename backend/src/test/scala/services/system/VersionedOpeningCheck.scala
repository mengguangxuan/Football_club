package services.system

import services.tactics.api.GetTeamTacticsMessage
import cats.effect.{ExitCode, IO, IOApp}
import cats.syntax.all.*
import io.circe.parser.decode
import io.circe.syntax.*
import services.competition.objects.CompetitionSeason
import services.squad.objects.{Coach, Team}
import java.nio.file.{Files, Path}
import services.athlete.api.GetAthletesMessage
import services.accounts.api.{ChooseClubMessage, InitializeAccountsMessage, ListClubsMessage, RegisterMessage}
import services.career.api.{CreateVersionedCareerMessage, ImportOpeningMessage, StartImportedCareerMessage}
import services.squad.objects.TeamId
import services.career.objects.{CareerId, ImportedOpening}
import services.career.objects.apiTypes.WorldWrite
import services.squad.api.GetRegisteredSquadMessage
import services.matches.api.{GetNextKickoffMessage, GetTeamFixturesMessage}
import services.competition.api.{GetSeasonMessage, GetStandingsMessage}
import services.timeline.api.ResolveRevisionMessage

/** Check a generated opening without writing to the user's database. */
object VersionedOpeningCheck extends IOApp:
  def run(args: List[String]): IO[ExitCode] = args match
    case file :: Nil =>
      for
        input <- IO.blocking(Files.readString(Path.of(file)))
        opening <- IO.fromEither(decode[ImportedOpening](input))
        setup = opening.setup
        id = CareerId("opening-check")
        command = CreateVersionedCareerMessage(WorldWrite(id, -1, "start"), id.value, opening)
        _ <- SmokeDatabase.empty { db =>
          for
            _ <- db.initialize(VersionedStore.initialize)
            saved <- db.runTransaction(command.plan)
            _ <- IO(assert(saved.exists(_.revision == 0), saved))
            retry <- db.runTransaction(command.plan)
            _ <- IO(assert(retry == saved))
            at <- db.runTransaction(ResolveRevisionMessage(id).plan).map(_.toOption.get)
            season <- db.runTransaction(GetSeasonMessage(at, opening.season.id).plan)
            table <- db.runTransaction(GetStandingsMessage(at, opening.season.id).plan)
            next <- db.run(GetNextKickoffMessage(at, opening.season.endsAt).plan)
            _ <- IO {
              assert(season.contains(opening.season))
              assert(table.exists(_.toSet == opening.season.initialStandings.get.toSet))
              assert(next == opening.fixtures.map(_.kickoff).minOption)
            }
            players <- db.runTransaction(GetAthletesMessage(at, setup.athletes.map(_.id).toSet).plan)
            _ <- IO(assert(players.exists(_.map(p => p.id -> p).toMap == setup.athletes.map(p => p.id -> p).toMap)))
            _ <- setup.teams.traverse_ { team =>
              val expected = setup.squads.filter(m => m.teamId == team.id && !m.startsAt.isAfter(at.instant)
                && m.endsAt.forall(_.isAfter(at.instant))).map(_.athleteId).toSet
              val fixtures = opening.fixtures.filter(m => m.home == team.id || m.away == team.id).sortBy(_.kickoff)
              db.runTransaction(GetTeamFixturesMessage(at, team.id, at.instant, opening.season.endsAt).plan).map(actual =>
                assert(actual.contains(fixtures))) *>
              db.runTransaction(GetTeamTacticsMessage(at, team.id).plan).map(_.toOption.get).map(tactics => assert(tactics.size == 1 && tactics.head.version == 1)) *>
              db.runTransaction(GetRegisteredSquadMessage(at, team.id, at.instant).plan).map { response =>
                assert(response.exists(s => s.members == expected && s.available.subsetOf(s.members)))
              }
            }
            _ <- IO.println(s"Verified ${setup.teams.size} teams, ${setup.athletes.size} athletes and ${opening.fixtures.size} fixtures at revision zero")
          yield ()
        }
        _ <- SmokeDatabase.use { db =>
          for
            _ <- db.initialize(InitializeAccountsMessage().plan)
            imported <- db.runTransaction(ImportOpeningMessage(opening).plan)
            _ <- IO(assert(imported.contains(true), imported))
            session <- db.runTransaction(RegisterMessage("opening_check", "fake-test-password").plan)
            account = session.toOption.get.account.id
            clubs <- db.runTransaction(ListClubsMessage().plan)
            team = TeamId(clubs.toOption.get.find(_.available).get.club.id)
            chosen <- db.runTransaction(ChooseClubMessage(account, team.value).plan)
            _ <- IO(assert(chosen.isRight, chosen))
            start = StartImportedCareerMessage(account)
            saved <- db.runTransaction(start.plan)
            retry <- db.runTransaction(start.plan)
            _ <- IO(assert(saved.contains(true) && retry == saved, (saved, retry)))
            routes = new SmokeRoutes(db)
            field = "worldId" -> account.asJson
            teams <- routes.read[Vector[Team]]("getteams", field)
            seasons <- routes.read[Vector[CompetitionSeason]]("getseasons", field)
            coaches <- routes.read[Vector[Coach]]("getcoaches", field)
            _ <- IO(assert(teams.toSet == setup.teams.toSet && seasons == Vector(opening.season) && coaches.size == 1))
            query = GetTeamFixturesMessage(CareerId(account), team, setup.at, opening.season.endsAt, Some(0L))
            actual <- db.runTransaction(query.plan)
            expected = opening.fixtures.filter(m => m.home == team || m.away == team).sortBy(_.kickoff)
            _ <- IO(assert(actual.contains(expected)))
            _ <- IO.println(s"Verified imported career and retry for ${team.value}, ${expected.size} fixtures")
          yield ()
        }
      yield ExitCode.Success
    case _ => IO.raiseError(new IllegalArgumentException("Expected the path to an opening JSON file"))
