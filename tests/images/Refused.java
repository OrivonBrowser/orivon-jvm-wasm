// What a program without a window is told: the exception it expects, of the same class as on a computer with no screen.
import java.awt.*;
import java.awt.datatransfer.*;
import javax.print.*;
import javax.sound.sampled.*;
import javax.swing.*;

public class Refused {
    interface Act { Object run() throws Exception; }

    static void tell(String name, Act act) {
        try {
            System.out.println(name + ": " + act.run());
        } catch (Throwable t) {
            System.out.println(name + ": " + t.getClass().getName());
        }
    }

    public static void main(String[] args) {
        tell("headless", GraphicsEnvironment::isHeadless);
        tell("frame", () -> new Frame("x"));
        tell("swing frame", () -> new JFrame("x"));
        tell("message", () -> { JOptionPane.showMessageDialog(null, "x"); return "shown"; });
        tell("robot", Robot::new);
        tell("screen", () -> Toolkit.getDefaultToolkit().getScreenSize());
        tell("screens", () -> GraphicsEnvironment.getLocalGraphicsEnvironment().getScreenDevices());
        tell("clipboard", () -> Toolkit.getDefaultToolkit().getSystemClipboard());
        tell("tray", SystemTray::isSupported);
        tell("desktop", Desktop::isDesktopSupported);
        tell("taskbar", Taskbar::isTaskbarSupported);
        tell("splash", SplashScreen::getSplashScreen);
        tell("mouse", MouseInfo::getPointerInfo);
        tell("beep", () -> { Toolkit.getDefaultToolkit().getColorModel(); return "a colour model"; });
        tell("mixers", () -> AudioSystem.getMixerInfo().length);
        tell("clip", AudioSystem::getClip);
    }
}
