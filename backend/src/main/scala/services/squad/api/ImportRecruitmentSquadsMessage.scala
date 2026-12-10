package services.squad.api

import cats.effect.IO
import cats.syntax.all.*
import java.sql.Connection
import services.accounts.objects.ClubLeague
import services.squad.objects.RecruitmentImport
import services.squad.tables.RecruitmentClubTable.RecruitmentClubTable
import services.squad.tables.RecruitmentRosterTable.RecruitmentRosterTable
import services.system.api.APIMessage

final case class ImportRecruitmentSquadsMessage(snapshot: RecruitmentImport) extends APIMessage[Either[String, Int]]:
  override def plan(connection: Connection): IO[Either[String, Int]] =
    val byLeague = snapshot.squads.groupBy(_.league)
    val leagueSizes = Map(
      ClubLeague.PremierLeague -> 20, ClubLeague.LaLiga -> 20, ClubLeague.SerieA -> 20,
      ClubLeague.Bundesliga -> 18, ClubLeague.Ligue1 -> 18
    )
    val complete = byLeague.nonEmpty && byLeague.forall { (league, squads) => squads.size == leagueSizes(league) }
    val validSquads = snapshot.squads.map(_.teamId).distinct.size == snapshot.squads.size && snapshot.squads.forall { squad =>
      squad.teamId > 0 && squad.name.trim.nonEmpty && squad.players.size >= 11 &&
        squad.players.map(_.athleteId).distinct.size == squad.players.size && squad.players.forall { player =>
          player.athleteId.value.matches("api-football-[1-9][0-9]*") && player.name.trim.nonEmpty
        }
    }
    if !complete || !validSquads then IO.pure(Left("Recruitment import requires complete leagues with valid, unique club rosters."))
    else
      val season = snapshot.seasonStart
      byLeague.toVector.traverse { (league, squads) =>
        RecruitmentClubTable.latestDate(connection, season, league).flatMap { latest =>
          if latest.exists(_.isAfter(snapshot.observedOn)) then IO.pure(0)
          else
            (RecruitmentRosterTable.clear(connection, season, league) *>
              RecruitmentClubTable.clear(connection, season, league) *>
              RecruitmentClubTable.insert(connection, season, snapshot.observedOn, squads) *>
              RecruitmentRosterTable.insert(connection, season, squads)).as(squads.size)
        }
      }.map(counts => Right(counts.sum))
