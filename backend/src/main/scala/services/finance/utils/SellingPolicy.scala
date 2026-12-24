package services.finance.utils

private[finance] object SellingPolicy:
  def options(value: Long, higher: Int, last: Option[Long], offer: Option[Long]): Vector[Choice] =
    val premium = if higher < 4 then 115 else if higher < 12 then 100 else 90
    val floor = value * premium / 100
    val ask = last.getOrElse(value * (premium + 15) / 100)
    offer match
      case None => Vector(Choice("Asking", ask, "我们可以谈，但需要足够的资金寻找替代者。"),
        Choice("AskingFirm", ask + value / 10, "赛季中途放人有风险，只有足够的溢价才值得考虑。"))
      case Some(n) =>
        val accept = Choice("Accepted", n, "我们接受这份报价，可以办理转会。")
        val reject = Choice("Rejected", ask, "报价与我们的预期相差太远，请提高出价。")
        val counter = Choice("Counter", ((ask + n) / 2).max(floor).max(n + 1),
          "我们可以让一步，希望贵方也能提高报价。")
        if n == ask then Vector(accept)
        else if n < floor * 3 / 4 then Vector(reject)
        else if n < floor then Vector(counter, reject)
        else if n - floor < (ask - floor) / 2 then Vector(counter, accept)
        else Vector(accept, counter)
