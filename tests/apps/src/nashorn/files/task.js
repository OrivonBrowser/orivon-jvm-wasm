var s = "";
function fib(n) { return n < 2 ? n : fib(n - 1) + fib(n - 2); }
out(fib(24));
var a = []; for (var i = 0; i < 100000; i++) a.push((i * 7919) % 100003);
a.sort(function (x, y) { return x - y; }); out(a[0] + " " + a[99999] + " " + a.length);
var o = {}; "the quick brown fox the end".split(" ").forEach(function (w) { o[w] = (o[w] || 0) + 1; });
out(JSON.stringify(o));
function counter() { var n = 0; return function () { return ++n; }; }
var c = counter(); c(); out(c());
try { null.x(); } catch (e) { out(e.name); }
out("abc123def456".replace(/\d+/g, "<$&>"));
var L = Java.type("java.util.ArrayList"); var l = new L(); l.add("b"); l.add("a"); java.util.Collections.sort(l); out(l.toString());
out([1,2,3,4,5].map(function (x) { return x * x; }).reduce(function (x, y) { return x + y; }));
out(Math.pow(2, 60).toString());
