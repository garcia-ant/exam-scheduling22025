import oscar.modeling.models.UninstantiatedModel
import oscar.modeling.solvers.cp.Branchings.BranchingInstantiator
import oscar.modeling.solvers.cp.decompositions.RefinementStrategy
import oscar.modeling.solvers.cp.distributed.SubProblem
import oscar.modeling.models.cp.MemoCPModel
import oscar.modeling.constraints.Constraint

object Main extends App {
  // A very small concrete RefinementStrategy using Int as ordering
  implicit val intOrdering: Ordering[Int] = Ordering.Int

  val branching: BranchingInstantiator = (m: MemoCPModel) => new oscar.modeling.solvers.cp.Search {
    // no alternatives -> will be considered a solution node
    override def alternatives(): Seq[() => Unit] = Seq()
  }

  class SimpleRefinement extends RefinementStrategy[Int](branching)
  {
    override protected def generate(memoCPModel: MemoCPModel, assignment: List[Constraint], path: List[Int]): Int = path.size
  }

  // Minimal model: uses the trait directly
  val model = new UninstantiatedModel {}

  val strategy = new SimpleRefinement()

  val subs: List[SubProblem] = strategy.decompose(model, 3)

  println(s"Decomposition returned ${subs.size} subproblem(s)")
  subs.zipWithIndex.foreach { case (sp, idx) => println(s"Subproblem $idx: assignments=${sp.assignments.size}") }
}
