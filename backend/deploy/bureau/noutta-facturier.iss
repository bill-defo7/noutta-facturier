; =====================================================================
; Installeur Windows « NOUTTA Facturier » (version bureau, un seul PC)
; Compilé par construire-installeur.ps1 :
;   iscc /DAppVersion=1.1.0 /DSourceDir=<image jpackage> /DOutputDir=<sortie> noutta-facturier.iss
; =====================================================================

#ifndef AppVersion
  #define AppVersion "1.1.0"
#endif
#ifndef SourceDir
  #define SourceDir "..\..\target\bureau\image\NOUTTA Facturier"
#endif
#ifndef OutputDir
  #define OutputDir "..\..\target\bureau"
#endif

#define AppName "NOUTTA Facturier"
#define AppExe "NOUTTA Facturier.exe"
#define DataDir "C:\NOUTTA"

[Setup]
AppId={{6B8E2D41-7C3A-4F0B-9E15-2A9D4C7F1E36}
AppName={#AppName}
AppVersion={#AppVersion}
AppVerName={#AppName} {#AppVersion}
AppPublisher=NOUTTA SARL
AppComments=Facturation, ventes et stock
DefaultDirName={autopf}\{#AppName}
DefaultGroupName={#AppName}
DisableProgramGroupPage=yes
DisableDirPage=auto
OutputDir={#OutputDir}
OutputBaseFilename=NOUTTA-Facturier-Setup-{#AppVersion}
SetupIconFile=icone.ico
UninstallDisplayIcon={app}\{#AppExe}
UninstallDisplayName={#AppName}
Compression=lzma2/ultra64
SolidCompression=yes
ArchitecturesAllowed=x64compatible
ArchitecturesInstallIn64BitMode=x64compatible
PrivilegesRequired=admin
MinVersion=10.0
WizardStyle=modern
CloseApplications=yes
RestartApplications=no

[Languages]
Name: "fr"; MessagesFile: "compiler:Languages\French.isl"

[Dirs]
; Données hors du dossier programme, modifiables par tous les utilisateurs du PC,
; et JAMAIS supprimées à la désinstallation (ventes, stock, sauvegardes).
Name: "{#DataDir}"; Permissions: users-modify; Flags: uninsneveruninstall
Name: "{#DataDir}\donnees"; Permissions: users-modify; Flags: uninsneveruninstall
Name: "{#DataDir}\donnees\cache"; Permissions: users-modify; Flags: uninsneveruninstall
Name: "{#DataDir}\sauvegardes"; Permissions: users-modify; Flags: uninsneveruninstall
Name: "{#DataDir}\logs"; Permissions: users-modify; Flags: uninsneveruninstall

[Files]
Source: "{#SourceDir}\*"; DestDir: "{app}"; Flags: ignoreversion recursesubdirs createallsubdirs
Source: "LISEZMOI.txt"; DestDir: "{app}"; Flags: ignoreversion isreadme

[InstallDelete]
; Mise à jour : repartir d'un dossier programme propre (les données sont dans C:\NOUTTA)
Type: filesandordirs; Name: "{app}\app"
Type: filesandordirs; Name: "{app}\runtime"

[Icons]
Name: "{autodesktop}\{#AppName}"; Filename: "{app}\{#AppExe}"; Comment: "Ouvrir NOUTTA Facturier"
Name: "{group}\{#AppName}"; Filename: "{app}\{#AppExe}"
Name: "{group}\Restaurer une sauvegarde"; Filename: "{app}\{#AppExe}"; Parameters: "--restaurer"; Comment: "Remplacer les données par une sauvegarde"
Name: "{group}\Dossier des sauvegardes"; Filename: "{#DataDir}\sauvegardes"
Name: "{group}\Désinstaller {#AppName}"; Filename: "{uninstallexe}"

[Run]
Filename: "{app}\{#AppExe}"; Description: "Ouvrir NOUTTA Facturier maintenant"; Flags: nowait postinstall skipifsilent

[UninstallDelete]
Type: filesandordirs; Name: "{app}"

[Code]
function AncienServicePresent(): Boolean;
begin
  Result := RegKeyExists(HKLM, 'SYSTEM\CurrentControlSet\Services\noutta-facturier');
end;

function InitializeSetup(): Boolean;
begin
  Result := True;
  if AncienServicePresent() and not WizardSilent() then
    MsgBox('L''ancienne version « serveur » de NOUTTA Facturier est installée sur ce PC.' + #13#10#13#10 +
           'Avant de continuer, faites une sauvegarde depuis l''ancienne version' + #13#10 +
           '(Paramètres > Sauvegarde > Sauvegarder maintenant).' + #13#10#13#10 +
           'Après l''installation, reprenez ces données avec' + #13#10 +
           'menu Démarrer > NOUTTA Facturier > Restaurer une sauvegarde,' + #13#10 +
           'puis désinstallez l''ancienne version (voir LISEZMOI).',
           mbInformation, MB_OK);
end;
