class P { String n; int a }
def l = (1..5).collect { new P(n: "p$it", a: it * it) }
println l.collect { "${it.n}=${it.a}" }.join(",")
println l.sum { it.a }
new File("out.txt").text = "written by groovy"
println new File("out.txt").text
