// timeout: 180
import java.io.*;
import java.util.*;
import java.util.concurrent.TimeUnit;

public class Handles {
  public static void main(String[] args) throws Exception {
    ProcessHandle me = ProcessHandle.current(); System.out.println(me.pid() > 0); System.out.println(me.isAlive()); System.out.println(me.info().command().isPresent());
    System.out.println(me.parent().isPresent());
    Process p = new ProcessBuilder("/bin/sleep", "60").start(); ProcessHandle h = p.toHandle();
    System.out.println(h.isAlive() + " " + h.parent().map(x -> x.pid() == me.pid()).orElse(false) + " " + me.children().anyMatch(x -> x.pid() == h.pid()) + " " + ProcessHandle.of(h.pid()).isPresent());
    h.destroy(); h.onExit().get(30, TimeUnit.SECONDS); System.out.println(h.isAlive() + " " + p.waitFor());
    System.out.println(p.onExit().get().exitValue());
  }
}
