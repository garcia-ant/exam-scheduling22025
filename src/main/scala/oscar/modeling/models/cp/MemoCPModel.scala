package oscar.modeling.models.cp

import oscar.modeling.constraints.Constraint
import oscar.modeling.models.UninstantiatedModel

class MemoCPModel(base: UninstantiatedModel) {
  // declaration.apply(model) { ... }
  object declaration {
    def apply(m: MemoCPModel)(block: => Unit): Unit = block
  }

  private var addedConstraints: List[Constraint] = List()

  def pushState(): Unit = {}
  def popState(): Unit = {}
  def post(c: Constraint): Unit = { addedConstraints = addedConstraints :+ c }
  def getAddedConstraints: List[Constraint] = addedConstraints
  val optimisationMethod: Int = 0
}
