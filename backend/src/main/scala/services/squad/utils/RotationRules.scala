package services.squad.utils

import services.athlete.objects.apiTypes.ConditionSample
import services.matches.objects.apiTypes.AppearanceGame
import services.squad.objects.apiTypes.{RotationPlayer, SquadAt}

private[squad] object RotationRules:
  def overview(squad: SquadAt, history: Vector[ConditionSample], games: Vector[AppearanceGame]): Vector[RotationPlayer] =
    val last = history.map(s => s.athleteId -> s.condition).toMap
    val appearances = games.flatMap(_.players.toVector.flatten).groupBy(_.athleteId)
    squad.members.toVector.sortBy(_.value).map { id =>
      val entries = appearances.getOrElse(id, Vector.empty)
      val inTeam = games.filter(_.members(id))
      val missing = inTeam.count(_.players.isEmpty)
      val used = entries.filter(_.enteredMs.isDefined)
      RotationPlayer(id, squad.available(id), last(id), used.count(_.started), used.count(!_.started),
        entries.size - used.size, inTeam.size - missing - entries.size, missing, games.size - inTeam.size,
        used.map(_.playedMs.toLong).sum)
    }
