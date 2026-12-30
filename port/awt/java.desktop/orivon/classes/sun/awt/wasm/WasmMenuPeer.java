/*
 * browser-jvm: AWT for a web page. Licensed like OpenJDK, under the GNU
 * General Public License version 2 with the "Classpath" exception; see the
 * LICENSE file that accompanies this code.
 */
package sun.awt.wasm;

import java.awt.Event;
import java.awt.Font;
import java.awt.Menu;
import java.awt.MenuComponent;
import java.awt.MenuItem;
import java.awt.peer.CheckboxMenuItemPeer;
import java.awt.peer.MenuBarPeer;
import java.awt.peer.PopupMenuPeer;

import sun.lwawt.LWToolkit;

/**
 * The peer of a menu bar, a menu or an item of one. It keeps nothing: what is
 * shown is made from the menus themselves (WasmMenu), anew when they change.
 */
final class WasmMenuPeer implements MenuBarPeer, PopupMenuPeer, CheckboxMenuItemPeer {
    private final MenuComponent target;

    WasmMenuPeer(MenuComponent target) {
        this.target = target;
    }

    private void changed() {
        WasmMenu.changed(target);
    }

    @Override
    public void dispose() {
        WasmMenu.disposed(target);
        LWToolkit.targetDisposedPeer(target, this);
    }

    @Override
    public void setFont(Font f) {
        changed();
    }

    // ---- a menu bar ----

    @Override
    public void addMenu(Menu m) {
        changed();
    }

    @Override
    public void delMenu(int index) {
        changed();
    }

    @Override
    public void addHelpMenu(Menu m) {
        changed();
    }

    // ---- a menu ----

    @Override
    public void addItem(MenuItem item) {
        changed();
    }

    @Override
    public void delItem(int index) {
        changed();
    }

    @Override
    @SuppressWarnings("deprecation")
    public void show(Event e) {
        WasmMenu.show((Menu) target, (java.awt.Component) e.target, e.x, e.y);
    }

    // ---- an item ----

    @Override
    public void setLabel(String label) {
        changed();
    }

    @Override
    public void setEnabled(boolean enabled) {
        changed();
    }

    @Override
    public void setState(boolean state) {
        changed();
    }
}
