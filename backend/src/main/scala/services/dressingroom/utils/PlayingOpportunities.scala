package services.dressingroom.utils

import services.athlete.objects.AthleteId
import services.athlete.objects.apiTypes.ConditionSample
import services.matches.objects.MatchId
import services.matches.objects.apiTypes.MatchAppearances
import services.squad.objects.{SquadMembership, TeamId}

/** Work backwards only through the current spell. An unknown condition cannot prove an opportunity. */
private[dressingroom] object PlayingOpportunities:
  def missed(team: TeamId, candidates: Set[AthleteId], recent: Vector[MatchAppearances],
      periods: Vector[SquadMembership], changes: Vector[ConditionSample]): Map[AthleteId, Vector[MatchId]] =
    val history = changes.groupBy(_.athleteId)
    val since = periods.filter(p => p.teamId == team && p.endsAt.forall(_.isAfter(recent.head.kickoff)))
      .map(p => p.athleteId -> p.startsAt).toMap
    candidates.iterator.map { id =>
      val samples = history.getOrElse(id, Vector.empty)
      val games = recent.takeWhile(g => since.get(id).exists(!_.isAfter(g.kickoff)))
      val eligible = games.filter { game =>
        game.players.exists(_.athleteId == id) ||
          samples.findLast(s => !s.instant.isAfter(game.kickoff))
            .exists(_.condition.unavailableUntil.forall(!_.isAfter(game.kickoff)))
      }
      id -> eligible.takeWhile(g => !g.players.exists(p => p.athleteId == id && p.playedMs > 0)).map(_.matchId)
    }.toMap
