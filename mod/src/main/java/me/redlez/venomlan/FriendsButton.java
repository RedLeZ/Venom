package me.redlez.venomlan;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.Screens;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;

/** Splits the title screen's Options button to make room for a Friends button. */
public final class FriendsButton implements ClientModInitializer {
 @Override public void onInitializeClient() {
  ScreenEvents.AFTER_INIT.register((client, screen, width, height) -> {
   if (!(screen instanceof TitleScreen)) return;
   var buttons = Screens.getButtons(screen);
   AbstractWidget options = null;
   for (var button : buttons)
    if (button.getMessage().getContents() instanceof TranslatableContents text && text.getKey().equals("menu.options")) options = button;
   if (options == null) return;
   int half = (options.getWidth() - 2) / 2;
   options.setWidth(half);
   buttons.add(Button.builder(Component.literal("Friends"), b -> client.setScreen(new FriendsScreen(screen)))
     .bounds(options.getX() + half + 2, options.getY(), half, options.getHeight()).build());
  });
 }
}
