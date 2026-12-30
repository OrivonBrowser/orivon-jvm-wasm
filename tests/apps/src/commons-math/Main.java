import org.apache.commons.math3.linear.*;
import org.apache.commons.math3.analysis.integration.*;
import org.apache.commons.math3.ode.nonstiff.DormandPrince853Integrator;
import org.apache.commons.math3.optim.linear.*;
import org.apache.commons.math3.optim.nonlinear.scalar.GoalType;
import org.apache.commons.math3.transform.*;
import java.util.*;
public class Main {
    public static void main(String[] args) {
        System.out.println(new SimpsonIntegrator().integrate(1000000, Math::sin, 0, Math.PI));
        var y = new double[] {2, 0};
        new DormandPrince853Integrator(1e-8, 1, 1e-12, 1e-12).integrate(new org.apache.commons.math3.ode.FirstOrderDifferentialEquations() {
            public int getDimension() { return 2; }
            public void computeDerivatives(double t, double[] v, double[] d) { d[0] = v[1]; d[1] = 5 * (1 - v[0] * v[0]) * v[1] - v[0]; }
        }, 0, y, 100, y);
        System.out.println(y[0] + " " + y[1]);
        var sol = new SimplexSolver().optimize(new LinearObjectiveFunction(new double[] {3, 5}, 0), new LinearConstraintSet(new LinearConstraint(new double[] {1, 0}, Relationship.LEQ, 4), new LinearConstraint(new double[] {0, 2}, Relationship.LEQ, 12), new LinearConstraint(new double[] {3, 2}, Relationship.LEQ, 18)), GoalType.MAXIMIZE);
        System.out.println(Arrays.toString(sol.getPoint()) + " " + sol.getValue());
        var f = new FastFourierTransformer(DftNormalization.STANDARD); var sig = new double[1 << 16]; for (int i = 0; i < sig.length; i++) sig[i] = StrictMath.sin(i * 0.1);   // Math.sin differs in the last bit from one processor to another
        double e = 0; for (var c : f.transform(sig, TransformType.FORWARD)) e += c.abs(); System.out.println(e);
        var m = MatrixUtils.createRealMatrix(150, 150); for (int i = 0; i < 150; i++) for (int j = 0; j < 150; j++) m.setEntry(i, j, 1.0 / (i + j + 1) + (i == j ? 1 : 0));
        System.out.println(new LUDecomposition(m).getDeterminant() + " " + new SingularValueDecomposition(m).getConditionNumber());
    }
}
