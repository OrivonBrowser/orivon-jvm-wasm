package org.openjdk.jcstress.infra.runners;

/**
 * In place of jcstress's own class, first on the class path. Its own looks for the largest number of states that fits the heap in
 * some 200 steps, each of which starts a thread for each actor: here that takes longer than the test. This one begins with
 * the largest and takes a quarter each time that does not fit.
 */
public class ForkedTestConfig {
    public final SpinLoopStyle spinLoopStyle = SpinLoopStyle.HARD;
    public final int time;
    public final String generatedRunnerName;
    public final int maxFootprintMB = 20;
    public int strideSize = 256;
    public int strideCount = 40;
    public boolean localAffinity = false;
    public int[] localAffinityMap;

    public ForkedTestConfig(String generatedRunnerName, int time) {
        this.generatedRunnerName = generatedRunnerName;
        this.time = time;
        // Two megabytes or more a state, which its own search finds out by running out of memory.
        if (generatedRunnerName.contains(".large.")) { strideSize = 8; strideCount = 1; }
    }

    public void adjustStrideCount(ResourceEstimator estimator) {
        int count = strideSize * strideCount;
        while (count > 1 && !fits(estimator, count)) count /= 4;
        strideSize = Math.min(count, strideSize);
        strideCount = count / strideSize;
    }

    private boolean fits(ResourceEstimator estimator, int count) {
        try {
            long[] answer = new long[2];
            estimator.runWith(count, answer);
            return answer[0] <= maxFootprintMB * 1024L * 1024;
        } catch (OutOfMemoryError e) {
            return false;
        }
    }
}
