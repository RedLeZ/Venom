module me.redlez.venom {
 requires javafx.controls;
 requires javafx.fxml;
 requires javafx.web;
 requires java.net.http;
 requires java.prefs;
 uses me.redlez.dragonruntime.loader.LoaderProvider;
 opens me.redlez.venom to javafx.fxml;
 exports me.redlez.venom;
}
