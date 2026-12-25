# Venom Launcher

A JavaFX 21 Minecraft launcher with a Modrinth browser, pack maker, controller page and settings. Installing and launching use DragonRuntime (see `LICENSE-DragonRuntime`).

Not affiliated with Mojang or Microsoft.

## Run (Windows, JDK 21)

    .\mvnw.cmd clean javafx:run

Play is blocked until account verification is connected (`GameService.verified()`).

## Status

Friends is not connected. Saved controller settings are not applied to the game. CurseForge is not supported.

## History

See `git log`. The commits were reconstructed from the saved version of each development step.

## Releases

Every push to `main` builds the Windows app and publishes a release with the next patch number (1.0.0, then 1.0.1). To choose a version, open Actions > Release > Run workflow and enter it.

## Updating

In the packaged app, the Update button downloads the new release, replaces `Venom.exe`, `app` and `runtime`, and reopens the launcher. If the folder can't be written to, or when run from an IDE, it opens the release page. If an update goes wrong, see `%TEMP%\venom-update.log`.

## Discord status

1. Create an application at https://discord.com/developers/applications. Its name is what Discord shows.
2. `CLIENT_ID` in `integration/DiscordPresence.java` holds the Application ID; change it only if you make a new application.
3. Optional: under Rich Presence > Art Assets, upload an image named `venom`.
4. In the launcher, turn on Settings > Launcher > Show Discord status, then Save.

## Layout

    src/main/java/me/redlez/venom/
      Launcher, VenomApp   startup and splash
      ui/                  screen controllers and window helpers
      game/                installing and launching Minecraft, local files
      pack/                Modrinth modpacks and the pack maker
      integration/         updates, Discord status, gamepad
    src/main/java/me/redlez/dragonruntime/   the Minecraft runtime library
    src/main/resources/me/redlez/venom/      fxml/, css/, img/
    packaging/             Windows icon
