package services.squad

import services.squad.utils.RegistrationRules
import services.system.SmokeData.*

object RegistrationRulesTest:
  def main(args: Array[String]): Unit =
    val player = setup.squads.head
    val manager = setup.appointments.head
    val boundary = start.plusSeconds(30)
    def valid(members: Vector[services.squad.objects.SquadMembership]) =
      RegistrationRules.check(setup.teams, setup.coaches, members, setup.appointments).isRight
    assert(valid(setup.squads))
    assert(!valid(setup.squads :+ player.copy(teamId = away)))
    assert(!valid(Vector(player.copy(endsAt = Some(start)))))
    assert(valid(Vector(player.copy(endsAt = Some(boundary)), player.copy(teamId = away, startsAt = boundary))))
    assert(RegistrationRules.check(setup.teams, setup.coaches, setup.squads,
      setup.appointments :+ manager.copy(teamId = away)).isLeft)
    println("Registration interval checks passed")
