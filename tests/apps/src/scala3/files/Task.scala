import scala.concurrent.*, scala.concurrent.duration.*
import ExecutionContext.Implicits.global

enum E:
  case Num(v: Int)
  case Add(a: E, b: E)
  def eval: Int = this match
    case Num(v) => v
    case Add(a, b) => a.eval + b.eval

case class P(name: String, age: Int)

@main def task(): Unit =
  println((1 to 100).map(i => P(s"p$i", i % 41)).groupMapReduce(_.age % 3)(_.age)(_ + _).toSeq.sorted)
  println(E.Add(E.Num(2), E.Num(5)).eval)
  lazy val primes: LazyList[Int] = 2 #:: LazyList.from(3, 2).filter(n => primes.takeWhile(p => p * p <= n).forall(n % _ != 0))
  println(primes.take(30).mkString(","))
  val f = Future.traverse((1 to 200).toList)(i => Future(BigInt(i).pow(3)))
  println(Await.result(f, 30.seconds).sum)
  given Ordering[P] = Ordering.by(p => (-p.age, p.name))
  println(List(P("a", 1), P("b", 3), P("c", 3)).sorted)
