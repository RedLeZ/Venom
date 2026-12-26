package me.redlez.venom.ui;

import javafx.fxml.*;
import javafx.scene.*;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import javafx.stage.*;

public class FriendsController {
 @FXML private ListView<String> list;
 @FXML void initialize() { list.getItems().setAll("SampleSteve  |  playing", "SampleAlex  |  offline"); }
 @FXML void add() { /* TODO */ }
}
