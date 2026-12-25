package services.tactics.utils

import cats.data.NonEmptyVector
import cats.syntax.all.*
import io.circe.{Decoder, Json}
import io.circe.generic.semiauto.deriveDecoder
import io.circe.syntax.*
import services.athlete.objects.{AthleteId, Attribute, Rating}
import services.tactics.objects.*
import services.tactics.objects.apiTypes.*

/** The shared AI gateway accepts closed objects and homogeneous arrays.
  * Convert that transport subset to the normal domain unions before exposing a proposal. */
private[tactics] object TranslationWire:
  private def record(fields: (String, Json)*): Json = Json.obj(
    "type" -> "object".asJson, "additionalProperties" -> false.asJson,
    "properties" -> Json.obj(fields*), "required" -> fields.map(_._1).asJson)
  private def array(item: Json) = Json.obj("type" -> "array".asJson, "items" -> item)
  private def scalar(t: String) = Json.obj("type" -> t.asJson)
  private def choices(values: String*) = Json.obj("type" -> "string".asJson, "enum" -> values.asJson)
  private val text = scalar("string")
  private val number = scalar("number")
  private val kinds = Vector("Everyone","Players","FormationPositions","Positions")
  private def scope(options: Vector[String]) =
    record("kind" -> choices(options*), "values" -> array(text))
  private val target = scope(kinds)
  private val minima = record("attribute" -> choices(Attribute.values.map(_.productPrefix).toSeq*), "minimum" -> number)
  private val actions = BallAction.values.map(_.productPrefix).toVector ++ RunKind.values.map(_.productPrefix) ++
    Vector("StayWide") ++ DefenceAction.values.map(_.productPrefix)
  val schema: Json = record(
    "status" -> choices("Proposed","NeedsClarification","Unsupported"),
    "name" -> text, "explanation" -> text, "question" -> text, "requirements" -> array(text),
    "rules" -> array(record("target" -> target, "action" -> choices(actions*),
      "tendency" -> choices("Often","Balanced","Rarely"), "score" -> choices("Any","Leading","Level","Trailing"),
      "phase" -> choices("Any","Transition","Settled"), "side" -> choices("Any","Strong","Weak"),
      "within" -> number, "carrier" -> scope(kinds :+ "None"), "minimums" -> array(minima))),
    "limits" -> array(record("group" -> target, "kind" -> choices(RunKind.values.map(_.productPrefix).toSeq*),
      "maximum" -> scalar("integer"))))

  private case class Scope(kind: String, values: Vector[String]):
    def target: Either[String, Target] =
      val fields = kind match
        case "Everyone" => Json.obj()
        case "Positions" => Json.obj("kinds" -> values.asJson)
        case _ => Json.obj("ids" -> values.asJson)
      Either.cond(kind != "Everyone" || values.isEmpty, (), "Invalid Everyone")
        .flatMap(_ => Json.obj(kind -> fields).as[Target].leftMap(_.message))

  private case class Minimum(attribute: Attribute, minimum: Rating)
  private case class Preference(target: Scope, action: String, tendency: Tendency, score: String,
      phase: String, side: String, within: Double, carrier: Scope, minimums: Vector[Minimum]):
    def rule: Either[String, Rule] =
      for
        who <- target.target
        state <- Option.unless(score == "Any")(score).traverse(ScoreState.fromString)
        relative <- Option.unless(side == "Any")(side).traverse(RelativeSide.fromString)
        radius <- Option.unless(within == -1)(within).traverse(Metres.from)
        filter = OffBallFilter(relative, radius)
        _ <- Either.cond(carrier.kind != "None" || (carrier.values.isEmpty && minimums.isEmpty), (), "Missing carrier")
        _ <- Either.cond(minimums.distinctBy(_.attribute).size == minimums.size, (), "Duplicate minimum")
        holder <- Option.unless(carrier.kind == "None")(carrier).traverse(_.target)
        requested = Option.unless(phase == "Any")(phase)
        instruction <- if action == "Press" then
          for
            _ <- Either.cond(holder.isEmpty, (), "Defence cannot filter a teammate in possession")
            p <- requested.traverse(DefencePhase.fromString)
          yield Instruction.Defend(DefenceAction.Press, DefenceWhen(p, filter))
        else requested.traverse(AttackPhase.fromString).flatMap { p =>
          BallAction.values.find(_.productPrefix == action) match
            case Some(ball) => Either.cond(holder.isEmpty && filter == OffBallFilter(),
              Instruction.WithBall(ball, p), "Invalid ball condition")
            case None =>
              val support = if action == "StayWide" then Right(SupportAction.StayWide)
                else RunKind.fromString(action).map(SupportAction.Run.apply)
              val when = SupportWhen(p, filter, holder.map(t =>
                CarrierFilter(t, minimums.map(m => m.attribute -> m.minimum).toMap)))
              support.map(Instruction.Support(_, when))
        }
      yield Rule(who, instruction, tendency, state)

  private case class Cap(group: Scope, kind: RunKind, maximum: PlayerCount)
  private case class Output(status: String, name: String, explanation: String,
      question: String, requirements: Vector[String], rules: Vector[Preference], limits: Vector[Cap])
  private given Decoder[Scope] = deriveDecoder
  private given Decoder[Minimum] = deriveDecoder
  private given Decoder[Preference] = deriveDecoder
  private given Decoder[Cap] = deriveDecoder
  private given Decoder[Output] = deriveDecoder

  def parse(json: Json, formation: Formation, allowed: Set[AthleteId], original: String): Either[String, Translation] =
    json.as[Output].leftMap(_.message).flatMap { out =>
      val empty = out.rules.isEmpty && out.limits.isEmpty
      out.status match
        case "NeedsClarification" if empty && out.question.trim.nonEmpty && out.requirements.isEmpty =>
          Right(Translation.NeedsClarification(out.question))
        case "Unsupported" if empty && out.requirements.forall(_.trim.nonEmpty) =>
          NonEmptyVector.fromVector(out.requirements).toRight("Missing requirements").map(Translation.Unsupported.apply)
        case "Proposed" if !empty && out.question.isBlank && out.requirements.isEmpty && out.explanation.trim.nonEmpty =>
          for
            rules <- out.rules.traverse(_.rule)
            limits <- out.limits.traverse(l => l.group.target.map(RunLimit(_,l.kind,l.maximum)))
            id <- CoachTacticId.from("preview")
            entry = CoachTactic(id, out.name, original, rules, limits)
            tactic = Tactic(TacticId("preview"), 1, formation, TeamInstructions.default, Vector(entry))
            _ <- Either.cond(TacticRules.playerIds(tactic.entries).subsetOf(allowed), (), "Unknown player")
            _ <- TacticRules.validate(tactic, None).leftMap(_.toString)
          yield Translation.Proposed(out.name, out.explanation, rules, limits)
        case _ => Left("Invalid result branch")
    }
