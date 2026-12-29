/*
 * browser-jvm: AWT for a web page. Licensed like OpenJDK, under the GNU
 * General Public License version 2 with the "Classpath" exception; see the
 * LICENSE file that accompanies this code.
 */
package sun.awt.wasm;

import java.awt.AWTEvent;
import java.awt.Image;
import java.awt.Rectangle;
import java.awt.im.spi.InputMethod;
import java.awt.im.spi.InputMethodContext;
import java.awt.im.spi.InputMethodDescriptor;
import java.util.Locale;

/**
 * The keyboard, for programs that ask an InputContext about it. It composes nothing: the page does, and sends what came of
 * it as typed text.
 */
final class WasmInputMethod implements InputMethod {
    static final class Descriptor implements InputMethodDescriptor {
        @Override
        public Locale[] getAvailableLocales() {
            return new Locale[] {Locale.getDefault()};
        }

        @Override
        public boolean hasDynamicLocaleList() {
            return false;
        }

        @Override
        public String getInputMethodDisplayName(Locale input, Locale display) {
            return "Keyboard";
        }

        @Override
        public Image getInputMethodIcon(Locale input) {
            return null;
        }

        @Override
        public InputMethod createInputMethod() {
            return new WasmInputMethod();
        }
    }

    @Override
    public void setInputMethodContext(InputMethodContext context) {
    }

    @Override
    public boolean setLocale(Locale locale) {
        return locale.equals(Locale.getDefault());
    }

    @Override
    public Locale getLocale() {
        return Locale.getDefault();
    }

    @Override
    public void setCharacterSubsets(Character.Subset[] subsets) {
    }

    @Override
    public void setCompositionEnabled(boolean enable) {
        throw new UnsupportedOperationException("the browser composes");
    }

    @Override
    public boolean isCompositionEnabled() {
        throw new UnsupportedOperationException("the browser composes");
    }

    @Override
    public void reconvert() {
        throw new UnsupportedOperationException("the browser composes");
    }

    @Override
    public void dispatchEvent(AWTEvent event) {
    }

    @Override
    public void notifyClientWindowChange(Rectangle bounds) {
    }

    @Override
    public void activate() {
    }

    @Override
    public void deactivate(boolean isTemporary) {
    }

    @Override
    public void hideWindows() {
    }

    @Override
    public void removeNotify() {
    }

    @Override
    public void endComposition() {
    }

    @Override
    public void dispose() {
    }

    @Override
    public Object getControlObject() {
        return null;
    }
}
