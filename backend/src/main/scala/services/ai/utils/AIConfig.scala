package services.ai.utils

import scala.concurrent.duration.*
import services.ai.objects.AITask

private[ai] final case class AIConfig(enabled: Boolean = true, parallelism: Int = 2,
    waiting: Int = 6, timeout: FiniteDuration = 60.seconds, retries: Int = 1,
    model: String = AIConfig.defaultModel, executable: Option[String] = None,
    distro: Option[String] = None, python: String = "python3",
    tacticsModel: String = AIConfig.defaultTacticsModel):
  def modelFor(task: AITask): String = task match
    case AITask.General => model
    case AITask.TacticTranslation => tacticsModel

private[ai] object AIConfig:
  val defaultModel = "gpt-6-luna"
  val defaultTacticsModel = "gpt-6.3-astra"

  def load(env: Map[String, String]): AIConfig =
    def setting(name: String) = env.get("FOOTBALL_AI_" + name).map(_.trim).filter(_.nonEmpty)
    def int(name: String, default: Int, min: Int, max: Int) =
      setting(name).flatMap(_.toIntOption).filter(n => n >= min && n <= max).getOrElse(default)
    val windows = System.getProperty("os.name").startsWith("Windows")
    val distro = setting("WSL_DISTRO").orElse(if windows then env.get("FOOTBALL_GRF_WSL_DISTRO") else None)
    AIConfig(setting("ENABLED").forall(v => v == "1" || v.equalsIgnoreCase("true")),
      int("PARALLELISM", 2, 1, 8), int("WAITING", 6, 0, 64),
      int("TIMEOUT_SECONDS", 60, 1, 300).seconds, int("RETRIES", 1, 0, 2),
      setting("MODEL").getOrElse(defaultModel), setting("CODEX"), distro,
      setting("PYTHON").getOrElse(if windows && distro.isEmpty then "python" else "python3"),
      setting("TACTICS_MODEL").getOrElse(defaultTacticsModel))
