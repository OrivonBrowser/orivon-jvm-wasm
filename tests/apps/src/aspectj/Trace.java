import org.aspectj.lang.annotation.*;
import org.aspectj.lang.ProceedingJoinPoint;
@Aspect
public class Trace {
    @Around("execution(String Main.greet(String))")
    public Object around(ProceedingJoinPoint p) throws Throwable { return "<" + p.proceed() + ">"; }
}
