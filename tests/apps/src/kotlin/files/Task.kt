import kotlinx.coroutines.*
import kotlinx.coroutines.channels.*
import kotlinx.coroutines.flow.*

data class P(val name: String, val age: Int)
sealed interface E
data class Num(val v: Int) : E
data class Add(val a: E, val b: E) : E
fun eval(e: E): Int = when (e) { is Num -> e.v; is Add -> eval(e.a) + eval(e.b) }

fun main() = runBlocking {
    println((1..100).map { P("p$it", it % 41) }.groupBy { it.age % 3 }.mapValues { (_, v) -> v.sumOf { it.age } }.toSortedMap())
    println(eval(Add(Num(2), Add(Num(3), Num(4)))))
    val jobs = (1..10000).map { i -> async(Dispatchers.Default) { delay(5); i.toLong() } }
    println(jobs.awaitAll().sum())
    val ch = Channel<Int>(4)
    launch(Dispatchers.IO) { repeat(1000) { ch.send(it) }; ch.close() }
    var s = 0; for (x in ch) s += x
    println(s)
    println(flow { repeat(50) { emit(it) } }.filter { it % 2 == 0 }.map { it * it }.flowOn(Dispatchers.Default).toList().takeLast(3))
    println(sequence { var a = 0 to 1; while (true) { yield(a.first); a = a.second to a.first + a.second } }.take(15).joinToString())
    val r = withTimeoutOrNull(50) { delay(10000); 1 }
    println(r)
}
