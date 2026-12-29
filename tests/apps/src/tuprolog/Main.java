import alice.tuprolog.*;
public class Main {
    public static void main(String[] a) throws Exception {
        Prolog p = new Prolog();
        p.setTheory(new Theory(
            "permutation([],[]). permutation(L,[H|T]) :- select(H,L,R), permutation(R,T).\n" +
            "select(X,[X|T],T). select(X,[H|T],[H|R]) :- select(X,T,R).\n" +
            "nrev([],[]). nrev([H|T],R) :- nrev(T,RT), append(RT,[H],R).\n" +
            "queens(N,Qs) :- range(1,N,Ns), permutation(Ns,Qs), safe(Qs).\n" +
            "range(N,N,[N]) :- !. range(M,N,[M|T]) :- M < N, M1 is M+1, range(M1,N,T).\n" +
            "safe([]). safe([Q|Qs]) :- noattack(Q,Qs,1), safe(Qs).\n" +
            "noattack(_,[],_). noattack(Q,[Q1|Qs],D) :- Q =\\= Q1 + D, Q =\\= Q1 - D, D1 is D+1, noattack(Q,Qs,D1).\n" +
            "loop(0) :- !. loop(N) :- numl(30,L), nrev(L,_), M is N-1, loop(M).\n" +
            "numl(N,L) :- range(1,N,L).\n"));
        System.out.println(p.solve("queens(6,Qs).").getVarValue("Qs"));
        System.out.println(p.solve("loop(200).").isSuccess());
        SolveInfo s = p.solve("append(X,Y,[1,2,3]).");
        int n = 1;
        while (p.hasOpenAlternatives()) { s = p.solveNext(); if (s.isSuccess()) n++; }
        System.out.println(n);
    }
}
