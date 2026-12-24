package services.tactics.objects

import io.circe.HCursor

/** Circe derives the required fields. Also reject fields from a different branch. */
private[tactics] object TacticDecoding:
  def fields(names: String*)(cursor: HCursor): Boolean =
    cursor.keys.exists(_.forall(names.contains))

  def branch(allowed: (String, Set[String])*)(cursor: HCursor): Boolean =
    cursor.value.asObject.exists { obj =>
      obj.size == 1 && obj.toIterable.forall { (name, body) =>
        allowed.toMap.get(name).exists(keys => body.asObject.exists(_.keys.forall(keys.contains)))
      }
    }
