// A JVMTI agent in C, loaded by -agentpath: its load, events, capabilities, a function of its own called from Java, its unload.
// native: libagent.so agent.c
// vm: -agentpath:@APP@/libagent.so=hi
public class JniAgent { public static native int count(); public static void main(String[] a) { System.out.println("main ran"); try { System.out.println("classes seen " + (count() > 100)); } catch (UnsatisfiedLinkError e) { System.out.println("no count " + e.getMessage()); } } }
