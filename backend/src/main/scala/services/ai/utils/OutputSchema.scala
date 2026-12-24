package services.ai.utils

import io.circe.Json
import java.nio.charset.StandardCharsets.UTF_8

/** Deliberately small, closed subset. Fail early on unsupported constraints. */
private[ai] object OutputSchema:
  private def kind(s: Json) = s.hcursor.get[String]("type").getOrElse("")
  private val common = Set("type", "description")

  def valid(schema: Json): Boolean =
    kind(schema) == "object" && check(schema, 0) && schema.noSpaces.getBytes(UTF_8).length <= 32768

  private def check(s: Json, depth: Int): Boolean =
    val c = s.hcursor
    def only(extra: String*) = c.keys.exists(_.forall(k => common(k) || extra.contains(k)))
    depth <= 8 && (kind(s) match
      case "object" =>
        only("properties", "additionalProperties", "required") &&
          c.get[Boolean]("additionalProperties").contains(false) &&
          c.get[Map[String, Json]]("properties").exists { props =>
            c.get[Vector[String]]("required").exists(keys => keys.size == props.size && keys.toSet == props.keySet) &&
              props.values.forall(check(_, depth + 1))
          }
      case "array" => only("items") && c.get[Json]("items").exists(check(_, depth + 1))
      case "string" => only("enum") && (!c.downField("enum").succeeded ||
        c.get[Vector[String]]("enum").exists(_.nonEmpty))
      case "number" | "integer" | "boolean" | "null" => only()
      case _ => false)

  def matches(schema: Json, value: Json): Boolean =
    val c = schema.hcursor
    kind(schema) match
      case "object" => c.get[Map[String, Json]]("properties").exists { props =>
        value.asObject.exists(obj => obj.keys.toSet == props.keySet &&
          props.forall((k, spec) => obj(k).exists(matches(spec, _))))
      }
      case "array" => c.get[Json]("items").exists(item => value.asArray.exists(_.forall(matches(item, _))))
      case "string" => value.isString && c.get[Vector[Json]]("enum").toOption.forall(_.contains(value))
      case "number" => value.isNumber
      case "integer" => value.asNumber.exists(_.toLong.isDefined)
      case "boolean" => value.isBoolean
      case "null" => value.isNull
      case _ => false
