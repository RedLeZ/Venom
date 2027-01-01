# Venom Launcher

A Minecraft launcher written in JavaFX 21. You can browse Modrinth, make modpacks and play with friends from the same window.

Venom is not affiliated with Mojang or Microsoft.

## Features

- Modrinth browser and pack maker
- Friends list with online status and skins
- Venom Connect, a Fabric mod for Minecraft 1.21.1 that joins a friend when they open their world to LAN
- Controller page (saved settings are not applied to the game yet)
- Optional Discord status
- Update button

CurseForge is not supported.

## Download

Get the latest build from [Releases](https://github.com/RedLeZ/Venom/releases). Java is included.

| System | File |
| --- | --- |
| Windows, installer | `Venom-x.y.z-setup.exe` |
| Windows, portable | `Venom-x.y.z-windows.zip` |
| macOS, Apple Silicon | `Venom-x.y.z-mac-arm64.dmg` |
| macOS, Intel | `Venom-x.y.z-mac-intel.dmg` |
| Linux | `Venom-x.y.z-linux.flatpak` |

On Linux, install and start it with:

    flatpak install --user Venom-*-linux.flatpak
    flatpak run io.github.redlez.Venom

## Run from source

You need JDK 21.

Windows:

    .\mvnw.cmd clean javafx:run

macOS and Linux:

    sh mvnw clean javafx:run

## Updating

On Windows and macOS, the Update button downloads the new release, replaces the app and restarts it. The Windows installer version asks for permission first. If the launcher can't replace its own files, or on Linux, download the new version from Releases.

If an update goes wrong on Windows, check `%TEMP%\venom-update.log`.

## Discord status

Turn on **Settings > Launcher > Show Discord status**, then save.

## Project layout

    src/main/java/me/redlez/venom/
      Launcher, VenomApp   startup and splash
      ui/                  screen controllers and window helpers
      game/                installing and launching Minecraft, local files
      friends/             friend list, presence, skins
      pack/                Modrinth modpacks and the pack maker
      integration/         updates, Discord status, gamepad
    src/main/java/me/redlez/dragonruntime/   Minecraft runtime library
    src/main/resources/me/redlez/venom/      fxml/, css/, img/
    mod/                   Venom Connect
    packaging/             installer, icons, Flatpak files

## Releases

Each push to `main` that changes more than Markdown files builds all platforms and publishes a release with the next patch number. To pick a version, open **Actions > Release > Run workflow**.

## License

MIT, copyright RedLeZ and MOJ Studio. See [LICENSE](LICENSE). DragonRuntime, which installs and launches the game, has its [own license](LICENSE-DragonRuntime).
