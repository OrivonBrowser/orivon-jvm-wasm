import org.python.util.PythonInterpreter;
public class Main {
    public static void main(String[] a) {
        try (PythonInterpreter py = new PythonInterpreter()) { py.execfile("task.py"); }
    }
}
