public class Deep2 { static int d;
 static int loop(int n){ int s=0; for(int i=0;i<3;i++){ s+=i; if(i==2) { d=n; s+=loop(n+1); } } return s; }
 static double many(int n,double a,double b,long c,int e){ double x1=a*b,x2=a+b,x3=a-b,x4=x1*x2,x5=x3*x4,x6=x5+c,x7=x6*e,x8=x7-x1,x9=x8*x2; long y1=c+n,y2=y1*3,y3=y2^c,y4=y3+e; d=n; double r=many(n+1,x9,x8,y4,(int)y3); return r+x1+x2+x3+x4+x5+x6+x7+x8+x9+y1+y2+y3+y4; }
 static String s(int n){ d=n; return "a"+n+s(n+1)+n; }
 interface F { int f(int n); } static F f1=n->Deep2.f2.f(n+1), f2=n->{ d=n; return f1.f(n+1); };
 static int sw(int n){ d=n; switch(n%7){ case 0: return sw(n+1)+1; case 1: return 2*sw(n+1); case 2: try { return sw(n+1); } finally { d+=0; } default: synchronized(Deep2.class){ return sw(n+1)-1; } } }
 static java.util.List<Object> nest(int n){ var l=new java.util.ArrayList<Object>(); Object o=l; for(int i=0;i<n;i++){ var m=new java.util.ArrayList<Object>(); m.add(o); o=m; } l.add(1); return (java.util.List<Object>)o; }
 public static void main(String[] a){ Runnable[] r={()->loop(0),()->many(0,1,2,3,4),()->s(0),()->f1.f(0),()->sw(0),()->nest(100000).hashCode(),()->nest(100000).toString(),()->java.util.regex.Pattern.compile("(a|b)*c").matcher("ab".repeat(50000)).matches()};
  for(int k=0;k<6;k++) for(int i=0;i<r.length;i++) try { d=0; r[i].run(); System.out.println(i+" ended"); } catch(StackOverflowError e){ System.out.println(i+" SOE"); System.err.print(i+":"+d+" "); } } }
