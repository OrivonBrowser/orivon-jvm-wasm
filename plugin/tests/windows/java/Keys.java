// SPDX-License-Identifier: MIT
// Prints java.awt.event.KeyEvent's VK_ constants and InputEvent's masks, which the page's numbers are held to.
import java.awt.event.InputEvent;
import java.awt.event.KeyEvent;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;

public class Keys {
    public static void main(String[] args) throws Exception {
        for (Class<?> c : new Class<?>[] {KeyEvent.class, InputEvent.class}) {
            for (Field f : c.getDeclaredFields()) {
                if (!Modifier.isStatic(f.getModifiers()) || !Modifier.isPublic(f.getModifiers()) || f.getType() != int.class) continue;
                System.out.println(c.getSimpleName() + " " + f.getName() + " " + f.getInt(null));
            }
        }
        // The two that have no constant.
        for (int button = 4; button <= 5; button++) System.out.println("InputEvent BUTTON" + button + "_DOWN_MASK " + InputEvent.getMaskForButton(button));
    }
}
