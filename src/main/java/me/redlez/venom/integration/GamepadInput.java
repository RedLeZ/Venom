package me.redlez.venom.integration;

import org.lwjgl.glfw.GLFWGamepadState;
import static org.lwjgl.glfw.GLFW.*;

/** Reads the first connected gamepad. All GLFW calls stay on one thread. */
public final class GamepadInput {
 public record State(String name, float[] axes, boolean[] buttons) {}
 public static volatile State latest;
 public static volatile String error;
 private static boolean started;

 public static synchronized void start() {
  if (started) return;
  started = true;
  // GLFW only works on a Mac's first thread, which JavaFX is already using.
  if (System.getProperty("os.name", "").startsWith("Mac")) { error = "The controller preview isn't available on macOS yet."; return; }
  Thread t = new Thread(GamepadInput::poll, "venom-gamepad");
  t.setDaemon(true); t.start();
 }

 private static void poll() {
  try (var state = glfwInit() ? GLFWGamepadState.calloc() : null) {
   if (state == null) { error = "Controller support couldn't start."; return; }
   while (true) {
    glfwPollEvents();
    State found = null;
    for (int j = 0; j <= GLFW_JOYSTICK_LAST && found == null; j++) {
     if (!glfwJoystickIsGamepad(j) || !glfwGetGamepadState(j, state)) continue;
     float[] axes = new float[6]; boolean[] buttons = new boolean[15];
     for (int i = 0; i < 6; i++) axes[i] = state.axes(i);
     for (int i = 0; i < 15; i++) buttons[i] = state.buttons(i) == GLFW_PRESS;
     found = new State(glfwGetGamepadName(j), axes, buttons);
    }
    latest = found;
    Thread.sleep(16);
   }
  } catch (InterruptedException e) {
   Thread.currentThread().interrupt();
  } catch (Throwable e) { error = "Controller support failed: " + e.getMessage(); }
 }
}
