/*
 * browser-jvm: AWT for a web page. Licensed like OpenJDK, under the GNU
 * General Public License version 2 with the "Classpath" exception; see the
 * LICENSE file that accompanies this code.
 */
package sun.awt.wasm;

import java.awt.Image;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.locks.Condition;
import java.util.concurrent.locks.ReentrantLock;

import sun.awt.datatransfer.DataTransferer;
import sun.awt.datatransfer.ToolkitThreadBlockedHandler;

/**
 * Names formats for a drag. What is dragged never leaves the program, so nothing is ever made into bytes; the clipboard
 * does without this (WasmToolkit.PageClipboard).
 */
final class WasmDataTransferer extends DataTransferer {
    static final WasmDataTransferer INSTANCE = new WasmDataTransferer();

    private final List<String> names = new ArrayList<>();
    private final Map<String, Long> numbers = new HashMap<>();

    @Override
    protected synchronized Long getFormatForNativeAsLong(String name) {
        return numbers.computeIfAbsent(name, (n) -> {
            names.add(n);
            return (long) names.size();
        });
    }

    @Override
    protected synchronized String getNativeForFormat(long format) {
        return format < 1 || format > names.size() ? null : names.get((int) format - 1);
    }

    @Override
    public String getDefaultUnicodeEncoding() {
        return "UTF-8";
    }

    @Override
    public boolean isLocaleDependentTextFormat(long format) {
        return false;
    }

    @Override
    public boolean isFileFormat(long format) {
        return false;
    }

    @Override
    public boolean isImageFormat(long format) {
        return false;
    }

    private static IOException inside() {
        return new IOException("nothing is carried out of the program or into it");
    }

    @Override
    protected ByteArrayOutputStream convertFileListToBytes(ArrayList<String> files) throws IOException {
        throw inside();
    }

    @Override
    protected String[] dragQueryFile(byte[] bytes) {
        return null;
    }

    @Override
    protected Image platformImageBytesToImage(byte[] bytes, long format) throws IOException {
        throw inside();
    }

    @Override
    protected byte[] imageToPlatformBytes(Image image, long format) throws IOException {
        throw inside();
    }

    /** WasmDrag's thread waits here for the event thread. */
    private static final class Waiting extends ReentrantLock implements ToolkitThreadBlockedHandler {
        private static final long serialVersionUID = 1;
        private final transient Condition answered = newCondition();

        @Override
        public void enter() {
            // Woken for nothing or interrupted, the caller looks again.
            answered.awaitUninterruptibly();
        }

        @Override
        public void exit() {
            answered.signalAll();
        }
    }

    private static final Waiting WAITING = new Waiting();

    @Override
    public ToolkitThreadBlockedHandler getToolkitThreadBlockedHandler() {
        return WAITING;
    }
}
