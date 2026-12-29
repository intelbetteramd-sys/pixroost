#ifndef Stage
  #error Stage is required
#endif
[Setup]
AppId=PixroostVideoCheck
AppName=Pixroost Video Check
AppVersion=1.0
DefaultDirName={autopf}\Pixroost Video Check
DisableDirPage=yes
DisableProgramGroupPage=yes
UsePreviousAppDir=no
PrivilegesRequired=admin
ArchitecturesAllowed=x64compatible
ArchitecturesInstallIn64BitMode=x64compatible
OutputBaseFilename=Pixroost-Video-Check-x64
Compression=lzma2/fast
SolidCompression=yes
UninstallDisplayIcon={app}\Pixroost.exe
CloseApplications=no
RestartApplications=no
WizardStyle=modern
SetupLogging=no
[Languages]
Name: "english"; MessagesFile: "compiler:Default.isl"
Name: "russian"; MessagesFile: "compiler:Languages\Russian.isl"
[Files]
Source: "{#Stage}\*"; DestDir: "{app}"; Flags: ignoreversion recursesubdirs createallsubdirs
[Icons]
Name: "{commonprograms}\Pixroost Video Check"; Filename: "{app}\Pixroost.exe"
[Code]
function PrepareToInstall(var NeedsRestart: Boolean): String;
begin
  Result := '';
  if (CompareText(ExpandConstant('{app}'), 'C:\Program Files\Pixroost Video Check') <> 0) or DirExists(ExpandConstant('{app}')) then
    Result := CustomMessage('CleanInstall');
end;
[CustomMessages]
english.CleanInstall=Use a clean installation in C:\Program Files. Remove the previous Video Check build first.
russian.CleanInstall=Для установки в C:\Program Files сначала удалите предыдущую сборку Pixroost Video Check.
