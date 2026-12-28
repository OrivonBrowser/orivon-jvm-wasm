import java.util.*;
public class Deep {
  static int d; static void a(){ d++; a(); }
  static long b(long p,long q,long r,double s,Object o){ d++; long x=p*3,y=q^r; double z=s+x; return b(x,y,p,z,o)+y+(long)z; }
  static Object c(Object o){ d++; List<Object> l=new ArrayList<>(List.of(1)); l.replaceAll(Deep::c); return l; }
  static void e(int n){ d++; try { Deep.class.getDeclaredMethod("e",int.class).invoke(null,n+1); } catch(java.lang.reflect.InvocationTargetException x){ if(x.getCause() instanceof Error q) throw q; } catch(Exception x){ throw new RuntimeException(x);} }
  static void f(){ d++; synchronized(new Object()){ try { f(); } finally { d+=0; } } }
  interface R { void run(); }
  public static void main(String[] a) throws Exception { R[] rs={Deep::a,()->b(1,2,3,4,""),()->c(""),()->e(0),Deep::f};
    for(int k=0;k<3;k++) for(int i=0;i<rs.length;i++){ d=0; try { rs[i].run(); } catch(StackOverflowError e){ System.out.println(i+" SOE "+(k>=0?d:0)); } }
    Thread t=new Thread(()->{ d=0; try { a(); } catch(StackOverflowError e){ System.out.println("thread SOE "+d); } }); t.start(); t.join(); } }
