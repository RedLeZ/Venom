package me.redlez.venomlan;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.SharedConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.multiplayer.JoinMultiplayerScreen;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.resolver.ServerAddress;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.core.LogEvent;
import org.apache.logging.log4j.core.appender.AbstractAppender;
import org.apache.logging.log4j.core.config.Property;
import java.util.regex.Pattern;

import java.io.IOException;
import java.net.*;
import java.nio.file.*;
import java.util.*;

/**
 * Talks to the Venom launcher through two files in the game folder:
 * venom/lan-host.properties (we write it) and venom/lan-join.properties (the launcher writes it).
 */
public final class VenomLan implements ClientModInitializer {
 private final Path dir = FabricLoader.getInstance().getGameDir().resolve("venom");
 private static final Pattern DOMAIN = Pattern.compile("Domain assigned: ([a-z0-9.-]+\\.e4mc\\.link)");
 private int ticks;
 private String hosted = "", session = "";
 private volatile String domain = ""; // the public address e4mc gave this world
 private String joined = "";
 private volatile boolean probing;

 @Override public void onInitializeClient() {
  watchE4mc();
  ClientTickEvents.END_CLIENT_TICK.register(client -> {
   if (++ticks % 20 != 0) return; // once a second
   host(client);
   join(client);
  });
 }

 /** e4mc logs the address it was given, so we read it from there. */
 private void watchE4mc() {
  var appender = new AbstractAppender("venom-lan", null, null, true, Property.EMPTY_ARRAY) {
   @Override public void append(LogEvent event) {
    var found = DOMAIN.matcher(event.getMessage().getFormattedMessage());
    if (found.find()) domain = found.group(1);
   }
  };
  appender.start();
  ((org.apache.logging.log4j.core.Logger) LogManager.getLogger("e4mc")).addAppender(appender);
 }

 /** Tells the launcher when this world is open to LAN, and at which addresses. */
 private void host(Minecraft client) {
  var server = client.getSingleplayerServer();
  int port = server != null && server.isPublished() ? server.getPort() : 0;
  Path file = dir.resolve("lan-host.properties");
  try {
   if (port == 0) {
    if (!hosted.isEmpty()) {
     Files.deleteIfExists(file);
     hosted = session = domain = "";
    }
    return;
   }
   if (server.usesAuthentication()) server.setUsesAuthentication(false);
   var addresses = new ArrayList<String>();
   for (var card : Collections.list(NetworkInterface.getNetworkInterfaces())) {
    if (!card.isUp() || card.isLoopback()) continue;
    for (var ip : Collections.list(card.getInetAddresses()))
     if (ip instanceof Inet4Address && !ip.isLinkLocalAddress() && addresses.size() < 4)
      addresses.add(ip.getHostAddress() + ":" + port);
   }
   if (!domain.isEmpty()) addresses.add(domain); // last, so the same network is tried first
   String now = String.join(",", addresses);
   if (now.isEmpty() || now.equals(hosted)) return;
   if (session.isEmpty()) session = UUID.randomUUID().toString();
   Files.createDirectories(dir);
   Files.writeString(file, "lan=" + now + "\nsession=" + session
     + "\nmc=" + SharedConstants.getCurrentVersion().getName() + "\n");
   hosted = now;
  } catch (IOException e) {
   System.err.println("[Venom LAN] " + e);
  }
 }

 /** Joins a friend's world, but only from the menus, and only once per opening. */
 private void join(Minecraft client) {
  if (probing || !inMenu(client)) return;
  var offer = new Properties();
  try (var in = Files.newBufferedReader(dir.resolve("lan-join.properties"))) { offer.load(in); }
  catch (IOException e) { return; } // no friend is hosting
  String session = offer.getProperty("session", "");
  if (session.isEmpty() || session.equals(joined)
    || !SharedConstants.getCurrentVersion().getName().equals(offer.getProperty("mc"))) return;
  probing = true;
  var probe = new Thread(() -> {
   try {
    for (String address : offer.getProperty("lan", "").split(",")) {
     var parsed = ServerAddress.parseString(address);
     // An e4mc address goes through the relay, so only direct addresses are tested first.
     if (!address.endsWith(".e4mc.link")) {
      try (var socket = new Socket()) {
       socket.connect(new InetSocketAddress(parsed.getHost(), parsed.getPort()), 700);
      } catch (IOException unreachable) { continue; }
     }
     client.execute(() -> {
      if (!inMenu(client)) return;
      joined = session;
      var data = new ServerData(offer.getProperty("name", "Friend"), address, ServerData.Type.OTHER);
      ConnectScreen.startConnecting(client.screen, client, parsed, data, false, null);
     });
     break;
    }
   } finally { probing = false; }
  }, "venom-lan-probe");
  probe.setDaemon(true);
  probe.start();
 }

 private static boolean inMenu(Minecraft client) {
  return client.screen instanceof TitleScreen || client.screen instanceof JoinMultiplayerScreen;
 }
}
