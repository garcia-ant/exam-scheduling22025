package oscar.modeling.solvers.cp

import oscar.modeling.models.cp.MemoCPModel

trait Search {
  def alternatives(): Seq[() => Unit]
}

object Branchings {
  type BranchingInstantiator = MemoCPModel => Search
}
