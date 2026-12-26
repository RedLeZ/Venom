package me.redlez.venom.ui;

import me.redlez.venom.game.GameService;

import javafx.application.Platform;
import javafx.scene.Scene;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import javafx.stage.*;
import java.util.concurrent.CompletableFuture;

public final class JavaPrompt {
 private static Stage stage;
 private static Label text;
 private static ProgressBar bar;

 /** Called from the game thread; waits for the player's answer. */
 public static boolean ask(int major) {
  var answer = new CompletableFuture<Boolean>();
  Platform.runLater(() -> show(major, answer));
  return answer.join();
 }

 private static void show(int major, CompletableFuture<Boolean> answer) {
  text = new Label("Minecraft needs Java " + major + ". Download it now?");
  text.setWrapText(true);
  Button yes = new Button("Download"), manual = new Button("Install manually");
  yes.getStyleClass().add("primary");
  HBox buttons = new HBox(10, yes, manual);
  VBox box = new VBox(16, text, buttons);
  box.getStyleClass().add("card");
  box.setPrefSize(380, 160);

  stage = new Stage(StageStyle.UTILITY);
  stage.setTitle("Java required");
  Window.getWindows().stream().filter(Window::isShowing).findFirst().ifPresent(stage::initOwner);
  stage.initModality(Modality.WINDOW_MODAL);
  Scene scene = new Scene(box);
  scene.getStylesheets().add(JavaPrompt.class.getResource("/me/redlez/venom/css/venom.css").toExternalForm());
  stage.setScene(scene);

  yes.setOnAction(e -> {
   text.setText("Downloading Java " + major + "...");
   bar = new ProgressBar(-1);
   bar.setMaxWidth(Double.MAX_VALUE);
   box.getChildren().setAll(text, bar);
   answer.complete(true);
  });
  manual.setOnAction(e -> {
   try { new ProcessBuilder("rundll32", "url.dll,FileProtocolHandler", "https://adoptium.net/temurin/releases/?version=" + major).start(); }
   catch (java.io.IOException ex) { GameService.status.set("Visit adoptium.net to get Java " + major); }
   answer.complete(false);
   stage.close();
  });
  // Closing the window before choosing counts as no.
  stage.setOnHidden(e -> answer.complete(false));
  stage.show();
 }

 public static void progress(long done, long total) {
  Platform.runLater(() -> {
   if (bar == null) return;
   boolean finished = total > 0 && done >= total;
   bar.setProgress(total <= 0 || finished ? -1 : (double) done / total);
   if (finished) text.setText("Checking and unpacking Java...");
   else if (total > 0) text.setText("Downloading Java: " + done / 1_000_000 + " of " + total / 1_000_000 + " MB");
  });
 }

 public static void finished(String error) {
  Platform.runLater(() -> {
   if (bar == null) return;
   if (error == null) stage.close();
   else { text.setText("Java download failed: " + error); bar.setVisible(false); if (!stage.isShowing()) stage.show(); }
   bar = null;
  });
 }
}
