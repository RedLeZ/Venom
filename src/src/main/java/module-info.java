module me.redlez.venom {
 requires javafx.controls;
 requires javafx.fxml;
 requires java.net.http;
 requires java.prefs;
 requires org.lwjgl;
 requires org.lwjgl.glfw;
 requires org.lwjgl.natives;
 requires org.lwjgl.glfw.natives;
 requires java.desktop;
 requires jsvg;
 requires com.twelvemonkeys.imageio.webp;
 requires jdk.management;
 requires java.logging;
 uses me.redlez.dragonruntime.loader.LoaderProvider;
 opens me.redlez.venom.ui to javafx.fxml;
 exports me.redlez.venom;
}
