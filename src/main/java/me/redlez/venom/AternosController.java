package me.redlez.venom;

import javafx.fxml.FXML;
import javafx.scene.layout.StackPane;
import javafx.scene.web.WebView;

public class AternosController {
 // Kept between tab switches so you stay signed in while the launcher is open.
 private static WebView web;
 @FXML private StackPane holder;

 @FXML void initialize() {
  if (web == null) {
   web = new WebView();
   web.getEngine().load("https://aternos.org/servers/");
  }
  holder.getChildren().setAll(web);
 }
 @FXML void back() { var history = web.getEngine().getHistory(); if (history.getCurrentIndex() > 0) history.go(-1); }
 @FXML void reload() { web.getEngine().reload(); }
 @FXML void external() { openExternal(); }

 static void openExternal() {
  String url = "https://aternos.org/servers/";
  // A real Edge window without tabs or address bar. The launcher never sees the login.
  for (String root : new String[]{System.getenv("ProgramFiles(x86)"), System.getenv("ProgramFiles")}) {
   if (root == null) continue;
   var edge = java.nio.file.Path.of(root, "Microsoft", "Edge", "Application", "msedge.exe");
   if (java.nio.file.Files.exists(edge)) { start(edge.toString(), "--app=" + url); return; }
  }
  start("rundll32", "url.dll,FileProtocolHandler", url);
 }
 private static void start(String... command) {
  try { new ProcessBuilder(command).start(); }
  catch (java.io.IOException e) { GameService.status.set("Couldn't open the browser: " + e.getMessage()); }
 }
}
