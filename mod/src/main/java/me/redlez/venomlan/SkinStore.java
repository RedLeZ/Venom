package me.redlez.venomlan;

import com.mojang.blaze3d.platform.NativeImage;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.client.resources.PlayerSkin;
import net.minecraft.resources.ResourceLocation;

import java.io.IOException;
import java.nio.file.*;
import java.util.*;

/** Loads the skins the launcher leaves in the venom folder. Used on the render thread only. */
public final class SkinStore {
 private static final Path DIR = FabricLoader.getInstance().getGameDir().resolve("venom");
 private static final Map<String, PlayerSkin> byName = new HashMap<>();
 private static final Map<String, ResourceLocation> textures = new HashMap<>();
 private static long next;

 public static PlayerSkin find(String name) {
  if (System.currentTimeMillis() >= next) reload();
  return byName.get(name.toLowerCase(Locale.ROOT));
 }

 private static void reload() {
  next = System.currentTimeMillis() + 5_000;
  List<String> lines;
  try { lines = Files.readAllLines(DIR.resolve("skins.txt")); }
  catch (IOException e) { return; } // keep what we have
  byName.clear();
  for (String line : lines) {
   String[] v = line.split("\t");
   if (v.length != 3 || !v[2].matches("[0-9a-f]{64}")) continue;
   var texture = textures.computeIfAbsent(v[2], SkinStore::load);
   if (texture == null) continue;
   var model = Boolean.parseBoolean(v[1]) ? PlayerSkin.Model.SLIM : PlayerSkin.Model.WIDE;
   byName.put(v[0].toLowerCase(Locale.ROOT), new PlayerSkin(texture, null, null, null, model, true));
  }
 }

 private static ResourceLocation load(String hash) {
  try (var in = Files.newInputStream(DIR.resolve("skins").resolve(hash + ".png"))) {
   var image = NativeImage.read(in);
   if (image.getWidth() != 64 || image.getHeight() != 64) { image.close(); return null; }
   var id = ResourceLocation.fromNamespaceAndPath("venomlan", "skins/" + hash);
   Minecraft.getInstance().getTextureManager().register(id, new DynamicTexture(image));
   return id;
  } catch (IOException e) { return null; }
 }
}
