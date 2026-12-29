package rt;

/** What every generated class of a case is. `mode`: 0 the body, 1 through a caller, 2 in a loop of `n` rounds. */
public abstract class Case {
  public abstract void run(Sink s, int mode, int n);
}
