package services.system

import services.career.objects.ImportedOpening
import services.competition.objects.{CompetitionSeason, PointsRule, Standing}
import services.matches.objects.{Match, MatchId, MatchState}
import services.squad.objects.{SquadMembership, Team, TeamId}
import SmokeData.*

private[system] object SeasonData:
  private val clubs = Vector.tabulate(20)(i => Team(TeamId(s"club$i"), s"Club $i"))
    .updated(0, setup.teams.head).updated(10, setup.teams.last)
  private val players = clubs.map(t => t.id -> (if t.id == home then homeRoster else roster(t.id)))
  private val league = setup.copy(teams = clubs,
    athletes = players.flatMap(_._2),
    squads = players.flatMap((team, squad) => squad.map(a => SquadMembership(a.id, team, start, None))))
  val rows = clubs.map(t => Standing(t.id, 37, 0, 37, 0, 0, 0, 37))
  val competition = CompetitionSeason(season, "League", start, kickoff.plusSeconds(3600),
    clubs.map(_.id).toSet, PointsRule(3, 1, 0), Some(rows))
  val games = Vector.tabulate(10)(i =>
    Match(if i == 0 then fixture else MatchId(s"game$i"), season, clubs(i).id, clubs(i + 10).id, kickoff, MatchState.Scheduled))
  val opening = ImportedOpening("test", league, competition, games)
