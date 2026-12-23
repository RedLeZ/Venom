# Venom Launcher

A JavaFX 21 Minecraft launcher with a Modrinth browser, pack maker, controller page and settings. Installing and launching use DragonRuntime (see `LICENSE-DragonRuntime`).

Not affiliated with Mojang or Microsoft.

## Run (Windows, JDK 21)

    .\mvnw.cmd clean javafx:run

Play is blocked until account verification is connected (`GameService.verified()`).

## Status

Friends and Discord status are not connected. Saved controller settings are not applied to the game. CurseForge is not supported.

## History

See `git log`. The commits were reconstructed from the saved version of each development step.

## Releases

Every push to `main` builds the Windows app and publishes a release with the next patch number (1.0.0, then 1.0.1). To choose a version, open Actions > Release > Run workflow and enter it.
