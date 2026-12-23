package me.redlez.venom;

import javafx.application.Platform;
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
  var icon = new Image(getClass().getResource("icon.png").toExternalForm());
  var logo = new ImageView(icon);
  logo.setFitWidth(96); logo.setFitHeight(96);
  var bar = new ProgressBar(-1);
  bar.setPrefWidth(200);
  var box = new VBox(16, logo, new Label("Checking for updates..."), bar);
  box.setAlignment(Pos.CENTER);
  box.getStyleClass().add("shell");
  var splash = new Stage(StageStyle.UNDECORATED);
  splash.getIcons().add(icon);
  splash.setScene(styled(new Scene(box, 320, 280)));
  splash.show();
  splash.centerOnScreen();

  // Never wait more than a few seconds, so the launcher still opens when offline.
  CompletableFuture.runAsync(UpdateChecker::check)
    .completeOnTimeout(null, 6, TimeUnit.SECONDS)
    .thenCombine(CompletableFuture.runAsync(() -> {}, CompletableFuture.delayedExecutor(1, TimeUnit.SECONDS)), (a, b) -> a)
    .whenComplete((a, error) -> Platform.runLater(() -> { openLauncher(stage, icon); splash.close(); }));
 }

 private void openLauncher(Stage stage, Image icon) {
  try {
   Scene scene = styled(new Scene(FXMLLoader.load(getClass().getResource("Shell.fxml")), 420, 460));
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
  scene.getStylesheets().add(getClass().getResource("venom.css").toExternalForm());
  return scene;
 }
}
