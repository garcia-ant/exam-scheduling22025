package oscar.modeling.misc

object ComputeTimeTaken {
  def start(): Long = System.currentTimeMillis()
  def end(start: Long): Long = System.currentTimeMillis() - start
  // bring simple utilities into scope when importing ComputeTimeTaken._
  val dummy: Int = 0
}
