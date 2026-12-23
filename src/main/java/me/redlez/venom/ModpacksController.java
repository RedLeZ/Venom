package me.redlez.venom;

import javafx.fxml.*;
import javafx.scene.*;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import javafx.stage.*;

public class ModpacksController {
 @FXML private ComboBox<String> source, version, loader, category, sort;
 @FXML private TilePane grid;
 @FXML private VBox browse, detail;
 @FXML private Label packName;
 @FXML void initialize() {
  fill(source, "All sources", "CurseForge", "Modrinth");
  fill(version, "Any version", "1.21.1", "1.20.1", "1.12.2");
  fill(loader, "Any loader", "Fabric", "Forge", "NeoForge", "Quilt");
  fill(category, "Any category", "Adventure", "Tech", "Magic", "Optimization");
  fill(sort, "Most downloaded", "Recently updated", "Newest");
  for (int i = 1; i <= 8; i++) {
   String title = "Sample pack " + i;
   Button card = new Button(title + "\n" + (i % 2 == 0 ? "Modrinth" : "CurseForge"));
   card.getStyleClass().add("pack");
   card.setOnAction(e -> { packName.setText(title); toggle(true); });
   grid.getChildren().add(card);
  }
 }
 private void fill(ComboBox<String> box, String... items) { box.getItems().setAll(items); box.getSelectionModel().selectFirst(); }
 private void toggle(boolean open) { detail.setVisible(open); browse.setVisible(!open); }
 @FXML void back() { toggle(false); }
 @FXML void search() { /* TODO: query both APIs with the filters */ }
 @FXML void install() { /* TODO */ }
 @FXML void packSettings() { /* TODO */ }
}
