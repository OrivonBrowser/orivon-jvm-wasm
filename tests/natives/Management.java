import java.lang.management.*;
import java.nio.file.*;
import java.util.prefs.*;

public class Management {
  public static void main(String[] args) throws Exception {
    var os = (com.sun.management.UnixOperatingSystemMXBean) ManagementFactory.getOperatingSystemMXBean();
    System.out.println(os.getName() + " " + (os.getAvailableProcessors() > 0) + " " + (os.getTotalMemorySize() > 0) + " " + (os.getFreeMemorySize() > 0) + " " + (os.getOpenFileDescriptorCount() > 0) + " " + (os.getMaxFileDescriptorCount() > 0) + " " + (os.getProcessCpuTime() >= 0) + " " + (os.getCommittedVirtualMemorySize() > 0));
    System.out.println(ManagementFactory.getRuntimeMXBean().getPid() == ProcessHandle.current().pid()); MemoryUsage h = ManagementFactory.getMemoryMXBean().getHeapMemoryUsage(); System.out.println(h.getCommitted() > 0);
    ThreadMXBean t = ManagementFactory.getThreadMXBean(); System.out.println(t.getThreadCount() > 0); System.out.println(t.isThreadCpuTimeSupported() && t.getCurrentThreadCpuTime() > 0); System.out.println(t.dumpAllThreads(false, false).length > 0); System.gc(); long n = 0; for (var g : ManagementFactory.getGarbageCollectorMXBeans()) n += g.getCollectionCount(); System.out.println(n > 0);
    Preferences p = Preferences.userRoot().node("orivon/test"); p.put("k", "v"); p.flush(); System.out.println(Preferences.userRoot().node("orivon/test").get("k", "none")); p.removeNode(); Preferences.userRoot().flush();
    var hot = ManagementFactory.getPlatformMXBean(com.sun.management.HotSpotDiagnosticMXBean.class); Path d = Path.of("heap.hprof"); hot.dumpHeap(d.toString(), true); System.out.println(Files.size(d) > 100000); Files.delete(d);
  }
}
