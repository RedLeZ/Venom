package me.redlez.venomlan;

import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.io.IOException;
import java.nio.file.*;
import java.util.List;

/** Shows venom/friends.txt, which the launcher rewrites every few seconds. One friend per line: name, tab, status. */
final class FriendsScreen extends Screen {
 private final Screen parent;
 private final Path file = FabricLoader.getInstance().getGameDir().resolve("venom").resolve("friends.txt");
 private List<String> lines = List.of();
 private boolean connected;
 private int ticks;

 FriendsScreen(Screen parent) {
  super(Component.literal("Venom friends"));
  this.parent = parent;
 }

 @Override protected void init() {
  addRenderableWidget(Button.builder(Component.literal("Back"), b -> onClose())
    .bounds(width / 2 - 100, height - 30, 200, 20).build());
  load();
 }

 @Override public void tick() {
  if (++ticks % 20 == 0) load();
 }

 private void load() {
  try {
   // An old file means the launcher is closed.
   connected = System.currentTimeMillis() - Files.getLastModifiedTime(file).toMillis() < 20_000;
   lines = Files.readAllLines(file);
  } catch (IOException e) { connected = false; }
 }

 @Override public void render(GuiGraphics graphics, int mouseX, int mouseY, float delta) {
  super.render(graphics, mouseX, mouseY, delta);
  graphics.drawCenteredString(font, title, width / 2, 15, 0xFFFFFF);
  if (!connected || lines.isEmpty()) {
   String message = connected ? "No friends yet. Add them in the launcher." : "Keep the Venom launcher open to see friends.";
   graphics.drawCenteredString(font, message, width / 2, 50, 0xAAAAAA);
   return;
  }
  int y = 36, shown = 0;
  for (String line : lines) {
   if (y > height - 58) {
    graphics.drawCenteredString(font, "and " + (lines.size() - shown) + " more", width / 2, y, 0xAAAAAA);
    break;
   }
   String[] part = line.split("\t", 2);
   if (part.length < 2) continue;
   String label = switch (part[1]) {
    case "hosting" -> "World open";
    case "playing" -> "Playing";
    case "online" -> "Online";
    default -> "Offline";
   };
   int color = switch (part[1]) {
    case "hosting" -> 0xFF5555;
    case "playing", "online" -> 0x55FF55;
    default -> 0x888888;
   };
   graphics.drawString(font, part[0], width / 2 - 100, y, 0xFFFFFF);
   graphics.drawString(font, label, width / 2 + 100 - font.width(label), y, color);
   y += 14;
   shown++;
  }
 }

 @Override public void onClose() { minecraft.setScreen(parent); }
}
