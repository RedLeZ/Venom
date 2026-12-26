package me.redlez.venom;

import me.redlez.venom.game.GameService;
import me.redlez.venom.ui.ShellController;
import me.redlez.venom.integration.UpdateChecker;
import me.redlez.venom.ui.WindowResizer;

import javafx.animation.*;
import javafx.application.Platform;
import javafx.geometry.Insets;
import javafx.util.Duration;
import java.io.*;
import java.nio.file.*;
import javafx.fxml.FXMLLoader;
import javafx.geometry.Pos;
import javafx.scene.Scene;
import javafx.scene.control.*;
import javafx.scene.image.*;
import javafx.scene.layout.VBox;
import javafx.stage.*;
import java.util.concurrent.*;

public class VenomApp extends javafx.application.Application {
 @Override public void start(Stage stage) {
  loadFonts();
  var icon = new Image(getClass().getResource("/me/redlez/venom/img/icon.png").toExternalForm());
  var logo = new ImageView(icon);
  logo.setFitWidth(96); logo.setFitHeight(96);
  var status = new Label("Checking for updates...");
  var detail = new Label("Contacting GitHub");
  detail.getStyleClass().add("muted");
  var bar = new ProgressBar(0);
  bar.setPrefWidth(220);
  var box = new VBox(14, logo, status, bar, detail);
  box.setAlignment(Pos.CENTER);
  box.setPadding(new Insets(16));
  box.getStyleClass().add("shell");
  var splash = new Stage(StageStyle.UNDECORATED);
  splash.getIcons().add(icon);
  splash.setScene(styled(new Scene(box, 320, 280)));
  splash.show();
  splash.centerOnScreen();

  // The bar fills while we wait, up to the 6 second limit, so the launcher still opens when offline.
  var waiting = new Timeline(new KeyFrame(Duration.seconds(6), new KeyValue(bar.progressProperty(), 0.6)));
  waiting.play();

  CompletableFuture.supplyAsync(UpdateChecker::check)
    .completeOnTimeout("Update check is slow, skipping", 6, TimeUnit.SECONDS)
    .whenComplete((result, error) -> Platform.runLater(() -> {
     waiting.stop();
     bar.setProgress(0.7);
     detail.setText(error == null ? result : "Couldn't check for updates, skipping");
     after(0.8, () -> {
      status.setText("Loading launcher...");
      bar.setProgress(0.85);
      // A short pause lets the text appear before the window is built.
      after(0.2, () -> {
       try {
        openLauncher(stage, icon);
        splash.close();
       } catch (Throwable e) {
        showFailure(box, status, bar, detail, e);
       }
      });
     });
    }));
 }

 @Override public void stop() { me.redlez.venom.friends.FriendService.shutdown(); }

 /** Registers the display font so the stylesheet can use it by name. */
 private static void loadFonts() {
  for (String weight : new String[]{"Bold", "SemiBold"}) {
   try (var in = VenomApp.class.getResourceAsStream("/me/redlez/venom/font/ChakraPetch-" + weight + ".ttf")) {
    javafx.scene.text.Font.loadFont(in, 12);
   } catch (IOException e) {
    // The system font is used instead.
   }
  }
 }

 private static void after(double seconds, Runnable next) {
  var pause = new PauseTransition(Duration.seconds(seconds));
  pause.setOnFinished(e -> next.run());
  pause.play();
 }

 /** Shows why the launcher couldn't open, instead of leaving the splash spinning forever. */
 private void showFailure(VBox box, Label status, ProgressBar bar, Label detail, Throwable error) {
  error.printStackTrace();
  Throwable cause = error;
  while (cause.getCause() != null && cause.getCause() != cause) cause = cause.getCause();
  String message = cause.toString();
  var log = Path.of(System.getProperty("user.home"), "venom-error.log");
  try {
   var trace = new StringWriter();
   error.printStackTrace(new PrintWriter(trace));
   Files.writeString(log, trace.toString());
   message = "Details saved to " + log + "\n" + message;
  } catch (java.io.IOException e) {
   // The message on screen is still useful without the file.
  }
  status.setText("The launcher couldn't open");
  detail.setText(message);
  detail.setWrapText(true);
  var close = new Button("Close");
  close.setOnAction(e -> Platform.exit());
  box.getChildren().remove(bar);
  box.getChildren().add(close);
 }

 private void openLauncher(Stage stage, Image icon) {
  try {
   Scene scene = styled(new Scene(FXMLLoader.load(getClass().getResource("/me/redlez/venom/fxml/Shell.fxml")), 420, 460));
   stage.initStyle(StageStyle.UNDECORATED);
   stage.setResizable(false);
   stage.setScene(scene);
   stage.setTitle("Venom Launcher");
   stage.getIcons().add(icon);
   WindowResizer.attach(stage);
   String saved = GameService.prefs.get("username", "");
   if (!saved.isBlank()) ShellController.instance.signedIn(saved);
   stage.show();
   stage.centerOnScreen();
  } catch (java.io.IOException e) { throw new java.io.UncheckedIOException(e); }
 }

 private Scene styled(Scene scene) {
  scene.getStylesheets().add(getClass().getResource("/me/redlez/venom/css/venom.css").toExternalForm());
  return scene;
 }
}
