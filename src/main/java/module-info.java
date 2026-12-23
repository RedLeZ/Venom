module me.redlez.venom {
 requires javafx.controls;
 requires javafx.fxml;
 requires java.net.http;
 requires java.prefs;
 requires java.desktop;
 requires com.twelvemonkeys.imageio.webp;
 requires jdk.management;
 uses me.redlez.dragonruntime.loader.LoaderProvider;
 opens me.redlez.venom to javafx.fxml;
 exports me.redlez.venom;
}
