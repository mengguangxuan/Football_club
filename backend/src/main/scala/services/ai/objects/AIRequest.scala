package services.ai.objects

import io.circe.Json

/** Only the business caller selects the facts and prior dialogue for this turn. */
final case class AIRequest(instructions: String, input: String, context: Json = Json.obj(),
    history: Vector[DialogueTurn] = Vector.empty, task: AITask = AITask.General)
