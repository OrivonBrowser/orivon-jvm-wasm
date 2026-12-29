// jars: jansi-2.4.1.jar
// native: libjansi.so
import org.fusesource.jansi.*;
import org.fusesource.jansi.internal.CLibrary;
import static org.fusesource.jansi.Ansi.Color.*;
import static org.fusesource.jansi.Ansi.ansi;

/** jansi by its own library: what a program without a terminal is told, and colours written and taken out. */
public class Jansi {
    public static void main(String[] args) {
        System.out.println("library " + CLibrary.LOADED + " terminal " + CLibrary.isatty(1));
        System.out.println("sizes " + (CLibrary.WinSize.SIZEOF > 0) + " " + (CLibrary.Termios.SIZEOF > 0));
        CLibrary.Termios termios = new CLibrary.Termios();
        System.out.println("tcgetattr " + CLibrary.tcgetattr(0, termios) + " ioctl " + CLibrary.ioctl(1, CLibrary.TIOCGWINSZ, new CLibrary.WinSize()));
        String text = ansi().eraseScreen().fg(RED).a("Hello").fg(GREEN).bold().a(" World").reset().toString();
        System.out.println(text.replace("\033", "ESC"));
        AnsiConsole.systemInstall();
        AnsiConsole.out().println(text);
        System.out.println(AnsiConsole.out().getType() + " " + AnsiConsole.out().getMode());
        AnsiConsole.systemUninstall();
    }
}
