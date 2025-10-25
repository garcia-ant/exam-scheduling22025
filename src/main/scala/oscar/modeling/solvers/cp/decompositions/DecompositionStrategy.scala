package oscar.modeling.solvers.cp.decompositions

import oscar.modeling.models.UninstantiatedModel
import oscar.modeling.solvers.cp.distributed.SubProblem

trait DecompositionStrategy {
  def decompose(baseModel: UninstantiatedModel, count: Int): List[SubProblem]
  def parallelDecompose(baseModel: UninstantiatedModel, count: Int, numberThreads: Int, n: Int): List[SubProblem]
}
