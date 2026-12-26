package me.redlez.venom.ui;

import javafx.fxml.*;
import javafx.scene.*;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import javafx.stage.*;

public class LoginController {
 @FXML private TextField name;
 @FXML private Label error;
 @FXML void custom() { enter(); /* TODO: verify this account with your website */ }
 @FXML void offline() { enter(); /* TODO: offline session */ }
 private void enter() {
  String n = name.getText().trim();
  if (n.matches("\\w{3,16}")) ShellController.instance.signedIn(n);
  else error.setText("Use 3 to 16 letters, numbers or underscores.");
 }
}
