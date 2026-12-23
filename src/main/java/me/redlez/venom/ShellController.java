package me.redlez.venom;

import javafx.fxml.*;
import javafx.scene.*;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import javafx.stage.*;

import javafx.event.ActionEvent;
import javafx.scene.input.MouseEvent;
import javafx.geometry.Rectangle2D;

public class ShellController {
 static ShellController instance;
 @FXML private HBox sidebar;
 @FXML private Button update;
 @FXML private Label status;
 @FXML private ProgressBar bar;
 @FXML private StackPane content;
 @FXML private Label user;
 private double dx, dy;
 private Rectangle2D restore;

 @FXML void initialize() { instance = this;
  UpdateChecker.latest.addListener((o, a, v) -> {
   update.setText("Update " + v);
   update.setVisible(true); update.setManaged(true);
  });
  UpdateChecker.start();
  status.textProperty().bind(GameService.status);
  bar.progressProperty().bind(GameService.progress);
  bar.visibleProperty().bind(GameService.busy);
  logout(); }

 void signedIn(String name) {
  user.setText(name); GameService.username = name;
  sidebar.setVisible(true); sidebar.setManaged(true);
  open((Button) sidebar.getChildren().get(0));
 }
 @FXML void openUpdate() { UpdateChecker.openPage(); }
 void goHome() { open((Button) sidebar.getChildren().get(0)); }
 @FXML void logout() { sidebar.setVisible(false); sidebar.setManaged(false); show("Login"); }
 @FXML void navigate(ActionEvent e) { open((Button) e.getSource()); }
 private void open(Button b) {
  sidebar.getChildren().forEach(n -> n.getStyleClass().remove("active"));
  b.getStyleClass().add("active");
  show((String) b.getUserData());
 }
 private void show(String page) {
  try {
   Parent view = FXMLLoader.load(getClass().getResource(page + ".fxml"));
   content.getChildren().setAll(view);
   var fade = new javafx.animation.FadeTransition(javafx.util.Duration.millis(160), view);
   fade.setFromValue(0); fade.setToValue(1); fade.play();
  } catch (java.io.IOException ex) { throw new java.io.UncheckedIOException(ex); }
 }
 private Stage stage() { return (Stage) content.getScene().getWindow(); }
 @FXML void press(MouseEvent e) { dx = e.getSceneX(); dy = e.getSceneY(); }
 @FXML void drag(MouseEvent e) { if (restore == null) { stage().setX(e.getScreenX() - dx); stage().setY(e.getScreenY() - dy); } }
 @FXML void minimize() { stage().setIconified(true); }
 @FXML void close() { stage().close(); }
 @FXML void maximize() {
  Stage s = stage();
  Rectangle2D r = restore;
  if (r == null) {
   restore = new Rectangle2D(s.getX(), s.getY(), s.getWidth(), s.getHeight());
   r = Screen.getScreensForRectangle(s.getX(), s.getY(), s.getWidth(), s.getHeight()).get(0).getVisualBounds();
  } else restore = null;
  s.setX(r.getMinX()); s.setY(r.getMinY()); s.setWidth(r.getWidth()); s.setHeight(r.getHeight());
 }
}
