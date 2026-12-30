; Windows installer. The release workflow passes /DVersion=1.2.3
[Setup]
AppId={{6F1B7C52-9B0E-4C57-9E0A-2D6C8A41F3B7}
AppName=Venom
AppVersion={#Version}
DefaultDirName={autopf}\Venom
DefaultGroupName=Venom
PrivilegesRequired=admin
ArchitecturesAllowed=x64compatible
ArchitecturesInstallIn64BitMode=x64compatible
SetupIconFile=venom.ico
UninstallDisplayIcon={app}\Venom.exe
OutputDir=..
OutputBaseFilename=Venom-{#Version}-setup
Compression=lzma2
SolidCompression=yes

[Tasks]
Name: desktopicon; Description: "Create a desktop shortcut"

[Files]
Source: "..\dist\Venom\*"; DestDir: "{app}"; Flags: recursesubdirs ignoreversion

[InstallDelete]
; Old libraries from the previous version.
Type: filesandordirs; Name: "{app}\app"
Type: filesandordirs; Name: "{app}\runtime"

[Icons]
Name: "{group}\Venom"; Filename: "{app}\Venom.exe"
Name: "{autodesktop}\Venom"; Filename: "{app}\Venom.exe"; Tasks: desktopicon

[Run]
Filename: "{app}\Venom.exe"; Description: "Start Venom"; Flags: nowait postinstall runasoriginaluser skipifsilent
; A silent run is an update from inside Venom, so start it again.
Filename: "{app}\Venom.exe"; Flags: nowait runasoriginaluser; Check: WizardSilent
