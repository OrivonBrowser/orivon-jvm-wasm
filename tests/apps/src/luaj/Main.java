import org.luaj.vm2.*;
import org.luaj.vm2.lib.jse.*;
public class Main {
    public static void main(String[] a) {
        for (boolean compile : new boolean[] {false, true}) {
            Globals g = JsePlatform.standardGlobals();
            if (compile) org.luaj.vm2.luajc.LuaJC.install(g);
            g.load("local function fib(n) if n < 2 then return n end return fib(n-1)+fib(n-2) end print(fib(24)) "
                + "local t = {} for i = 1, 50000 do t[#t+1] = (i*7919) % 100003 end table.sort(t) print(t[1], t[#t]) "
                + "local co = coroutine.wrap(function(a) while true do a = coroutine.yield(a*2) end end) print(co(1), co(2), co(3)) "
                + "print(string.format('%5.2f|%s|%q', 3.14159, ('ab'):rep(3), 'x')) "
                + "local mt = {__add = function(p, q) return p.v + q.v end} print(setmetatable({v=1}, mt) + setmetatable({v=2}, mt)) "
                + "print(pcall(error, 'no', 0))", "task").call();
        }
        System.exit(0);
    }
}
