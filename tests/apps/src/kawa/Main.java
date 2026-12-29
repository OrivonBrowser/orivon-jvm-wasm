public class Main {
    public static void main(String[] a) throws Throwable {
        var s = new kawa.standard.Scheme();
        System.out.println(s.eval("(define (fib n) (if (< n 2) n (+ (fib (- n 1)) (fib (- n 2))))) (fib 24)"));
        System.out.println(s.eval("(apply * (let loop ((i 1) (l '())) (if (> i 40) l (loop (+ i 1) (cons i l)))))"));
        System.out.println(s.eval("(call-with-current-continuation (lambda (k) (for-each (lambda (x) (if (> x 3) (k x))) '(1 2 3 4 5)) 0))"));
        System.out.println(s.eval("(let loop ((i 0) (a 0)) (if (< i 3000000) (loop (+ i 1) (+ a (remainder i 7))) a))"));
    }
}
