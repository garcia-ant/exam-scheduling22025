package oscar.modeling.solvers.cp.distributed

import oscar.modeling.constraints.Constraint

case class SubProblem(assignments: List[Constraint]) {
  def addData(key: Any, value: Any): SubProblem = this
}

case object SubProblemDiscrepancy

object SubProblemMinBound {
  def compute(x: Any): Int = 0
}
