package services.squad.api

import cats.data.EitherT
import cats.effect.IO
import java.sql.Connection
import services.athlete.api.RegisterMarketAthletesMessage
import services.career.objects.CareerError
import services.squad.objects.SquadMembership
import services.squad.tables.RecruitmentRosterTable.RecruitmentRosterTable
import services.squad.tables.SquadMembershipTable.SquadMembershipTable
import services.squad.tables.TeamVersionTable.TeamVersionTable
import services.squad.utils.RegistrationRules
import services.system.api.APIMessage
import services.timeline.api.ValidateStepMessage
import services.timeline.objects.WriteStep

final case class RegisterMarketMessage(step: WriteStep, opening: String)
    extends APIMessage[Either[CareerError, Unit]]:
  def plan(c: Connection) =
    (for
      _ <- EitherT(ValidateStepMessage(step).plan(c))
      rows <- EitherT.liftF(RecruitmentRosterTable.market(c))
      teams = rows.map(_._1).distinct
      members = rows.map((team, id) => SquadMembership(id, team.id, step.at.instant, None))
      current <- EitherT.liftF(TeamVersionTable.list(c, step.at))
      _ <- EitherT.cond[IO](teams.size == 76 && rows.size == 2366 &&
        rows.groupBy(_._1).values.forall(_.size >= 11) && !current.exists(_.marketLeague.isDefined),
        (), CareerError.InvalidState("转会市场阵容快照不完整或已导入"))
      _ <- EitherT.fromEither[IO](RegistrationRules.check(teams, Vector.empty, members, Vector.empty))
      _ <- EitherT(RegisterMarketAthletesMessage(step, opening, rows.map(_._2).toSet).plan(c))
      _ <- EitherT.liftF(TeamVersionTable.append(c, step, teams))
      _ <- EitherT.liftF(SquadMembershipTable.append(c, step,
        members.map(m => (s"market:${m.athleteId.value}", m, false))))
    yield ()).value
