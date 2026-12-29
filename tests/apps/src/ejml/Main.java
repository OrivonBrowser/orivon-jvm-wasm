import org.ejml.simple.SimpleMatrix;
public class Main {
    public static void main(String[] args) {
        var r = new java.util.Random(3);
        var a = SimpleMatrix.random_DDRM(400, 400, -1, 1, r);
        var b = SimpleMatrix.random_DDRM(400, 1, -1, 1, r);
        var p = a;
        for (int i = 0; i < 3; i++) p = p.mult(a).scale(0.05);
        System.out.printf("%.6e %.6f%n", p.normF(), p.trace());
        var x = a.solve(b); System.out.println(a.mult(x).minus(b).normF() < 1e-8);
        var s = a.transpose().mult(a);
        var ev = s.eig(); double m = 0; for (var v : ev.getEigenvalues()) m = Math.max(m, v.getReal()); System.out.printf("%.6f%n", m);
        var svd = a.svd(); System.out.printf("%.6f %.6f%n", svd.getSingleValue(0), a.determinant() / 1e200);
    }
}
