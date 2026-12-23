package me.redlez.venom;

import javafx.fxml.*;
import javafx.scene.*;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import javafx.stage.*;

public class VenomApp extends javafx.application.Application {
 @Override public void start(Stage stage) throws Exception {
  Scene scene = new Scene(FXMLLoader.load(getClass().getResource("Shell.fxml")), 1100, 700);
  scene.getStylesheets().add(getClass().getResource("venom.css").toExternalForm());
  stage.initStyle(StageStyle.UNDECORATED);
  stage.setMinWidth(900); stage.setMinHeight(600);
  stage.setScene(scene); stage.setTitle("Venom Launcher");
  stage.getIcons().add(new javafx.scene.image.Image(getClass().getResource("icon.png").toExternalForm()));
  WindowResizer.attach(stage);
  stage.show();
 }
}
