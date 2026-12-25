package services.tactics

import io.circe.parser.parse
import services.system.SmokeData.*
import services.tactics.objects.apiTypes.Translation
import services.tactics.utils.TranslationWire

object TranslationTest:
  def verify(): Unit =
    val text = """{"status":"Proposed","name":"直塞","explanation":"尝试打身后",
      "question":"","requirements":[],"rules":[{"target":{"kind":"Players","values":["home-5"]},
      "action":"ThroughBall","score":"Any","phase":"Any","side":"Any","tendency":"Often",
      "within":-1,"carrier":{"kind":"None","values":[]},"minimums":[]}],"limits":[]}"""
    def read(s: String) = TranslationWire.parse(parse(s).toOption.get, tactic.formation,
      homeRoster.map(_.id).toSet, "试试直塞")
    assert(read(text).exists(_.isInstanceOf[Translation.Proposed]))
    assert(read(text.replace("home-5", "invented")).isLeft)
    assert(read(text.replace("-1", "5")).isLeft)
    assert(read(text.replace("ThroughBall", "Teleport")).isLeft)
    assert(read(text.replace("Proposed", "Unsupported")).isLeft)
    val clarification = """{"status":"NeedsClarification","name":"","explanation":"","question":"谁前插？",
      "requirements":[],"rules":[],"limits":[]}"""
    assert(read(clarification).contains(Translation.NeedsClarification("谁前插？")))
