# Validation du chemin de mise à jour 1.8 → 1.9 → 2.0

Ce fichier est un protocole à faire exécuter par Claude (Claude Code) sur une machine de chaque OS :
Windows x64, macOS (Intel et Apple Silicon), Linux (deb, rpm, Arch, AppImage). Il se termine par un verdict
**VALIDÉ** ou **NON VALIDÉ** pour cette machine.

Prompt à donner à Claude sur la machine de test, depuis un clone du dépôt :

> Lis `docs/update-path-validation.md` et exécute le protocole sur cette machine, étape par étape. Demande-moi
> quand il faut cliquer dans l'app. Termine par le rapport demandé.

---

## Instructions pour Claude

Tu valides que les utilisateurs de KittyTune 1.8.0 (build JVM) arrivent sur KittyTune 2.x (build natif Nucleus)
sans bug et sans rien laisser de l'ancienne version. Le chemin réel est :

1. la 1.8.0 s'auto-met à jour vers la 1.9.0 (pont JVM, GitHub garde le flag « latest » sur la 1.9) ;
2. la 1.9.0 affiche l'écran de migration et installe la 2.x avec son updater de migration
   (`UpdateManager.startWindowsMigration` / `install-macos.sh` / paquets Linux, voir `data/NativeMigration.kt`).

Règles :
- Tu travailles sur une machine (ou VM) de test. Avant toute chose, **sauvegarde** les données KittyTune
  existantes (voir « Données » plus bas) et restaure-les à la fin si l'utilisateur le demande.
- Les clics dans l'app sont faits par l'utilisateur : dis-lui exactement quoi faire et attends sa réponse.
- Un point « obligatoire » en échec = **NON VALIDÉ**. N'arrondis jamais un échec en succès ; si tu ne peux pas
  vérifier un point, marque-le « NON VÉRIFIÉ » et explique pourquoi.
- Garde tous les logs (chemins plus bas) et cite les lignes utiles dans le rapport.

### Emplacements à connaître

| | Windows | macOS | Linux |
|---|---|---|---|
| Données (à conserver) | `%APPDATA%\KittyTune` | `~/.config/KittyTune` | `~/.config/KittyTune` |
| Cache (à conserver) | `%LOCALAPPDATA%\KittyTuneCache` | `~/.cache/KittyTuneCache` | `~/.cache/KittyTuneCache` |
| Install 1.x (JVM) | `%LOCALAPPDATA%\KittyTune\KittyTune.exe` (+ `app\`, `runtime\`) | `/Applications/KittyTune.app` (avec `Contents/runtime`) | `/opt/kitty-tune/bin/KittyTune` (+ `lib/runtime`) |
| Install 2.x (natif) | `%LOCALAPPDATA%\Programs\KittyTune\…\KittyTune.exe` (+ `nucleus_tao.dll`) | `/Applications/KittyTune.app` (sans `Contents/runtime`) | `/opt/kitty-tune/KittyTune` |
| Restes JVM à supprimer | `%USERPROFILE%\.javacpp\cache\<jar KittyTune>`, `%USERPROFILE%\.skiko\skiko-windows-*` | idem dans `~` | idem dans `~` |
| Log de migration | `%TEMP%\KittyTuneUpdates\kittytune_migration.log` (+ `_msi.log`) | `$TMPDIR/kittytune-mac-update-*/update.log` | sortie de pkexec/dpkg/rpm/pacman |

### Étape 0 — Préparation

1. Note l'OS, la version, l'architecture (`uname -m` / `$env:PROCESSOR_ARCHITECTURE`) et le type de paquet Linux.
2. Vérifie que `gh` est installé et authentifié (`gh auth status`), et que `python3` est disponible.
3. Si KittyTune est déjà installé : sauvegarde les dossiers Données et Cache dans un dossier daté, puis
   désinstalle KittyTune et vérifie que plus rien n'est installé (dossiers d'install absents, aucune entrée
   KittyTune dans les programmes / `dpkg -l | grep kitty` / `rpm -qa | grep -i kitty` / `pacman -Q kitty-tune`).
4. Crée un dossier de travail `kt-validation/` et fais toutes les étapes depuis là.

### Étape 1 — Récupérer les trois versions

- **1.8.0** (publiée) : `gh release download v1.8.0 -R alan7383/KittyTuneDesktop -p '<motif>' -D kt-validation/1.8.0`
  avec le bon motif : `*x64.msi` (Windows), `*-x64.dmg` ou `*-arm64.dmg` (macOS), `*amd64.deb` / `*x86_64.rpm` /
  `*.pkg.tar.zst` / `*.AppImage` (Linux, selon l'architecture).
- **1.9.0** (branche `release/1.9`) et **2.x** (branche `master`) : les installeurs viennent d'un lancement manuel
  du workflow, qui construit sans publier. Si l'utilisateur ne t'a pas donné les IDs de run :
  `gh run list -R alan7383/KittyTuneDesktop --workflow build-installers.yml --branch release/1.9 --limit 5`
  (idem `--branch master`), prends le dernier run **réussi**, puis
  `gh run download <id> -R alan7383/KittyTuneDesktop -D kt-validation/<version>`.
  Avant le 2 décembre 2026, la 1.9 se construisait depuis `master` et la 2.x depuis `nucleus-v2` : un run de cette
  époque reste valable (ex. 1.9.0 : run 46776723683 ; 2.x : run 46789356731).
  S'il n'y en a pas, demande à l'utilisateur de lancer
  `gh workflow run build-installers.yml -R alan7383/KittyTuneDesktop --ref release/1.9 -f macos_only=false` (et `--ref master -f macos_only=false`).
  Sans `-f macos_only=false`, le lancement manuel ne construit que les DMG macOS.
- Relève la version exacte de la 2.x depuis le nom de l'installeur (ex. `KittyTune-2.0.0-x64.msi`) : c'est le
  `tag_name` du flux de l'étape 4.

### Étape 2 — Installer la 1.8.0 et créer des données

1. Installe la 1.8.0 comme un utilisateur (double-clic MSI / glisser le `.app` dans Applications /
   `sudo dpkg -i` / `sudo dnf install` / `sudo pacman -U` / AppImage rendue exécutable, placée dans `~/Applications`).
2. Demande à l'utilisateur d'ouvrir KittyTune, de faire quelques réglages visibles (thème, langue), de créer une
   playlist locale avec un titre, puis de fermer complètement l'app (y compris depuis l'icône de notification).
   Sur Windows, demande-lui aussi d'épingler KittyTune à la barre des tâches et de garder le raccourci du Bureau.
3. Enregistre l'état « avant » : liste des fichiers du dossier Données (noms + tailles), contenu de
   `~/.javacpp/cache` et `~/.skiko` (noms des entrées), et sur Windows la liste des raccourcis `.lnk` dont la
   cible contient `KittyTune` (Bureau, menu Démarrer, `%APPDATA%\Microsoft\Internet Explorer\Quick Launch\User Pinned\TaskBar`).

### Étape 3 — 1.8.0 → 1.9.0

La 1.8.0 ne lit que `api.github.com/.../releases/latest` : on ne peut pas la rediriger vers un build de test. Ce
saut utilise le même mécanisme que toutes les mises à jour 1.x (paquet JVM → paquet JVM). On le valide donc en
installant le paquet 1.9.0 par-dessus la 1.8.0, comme le fait l'updater :

- Windows : `msiexec /i <1.9.0.msi> /qb MSIINSTALLPERUSER=1 ALLUSERS=2 INSTALLDIR="%LOCALAPPDATA%\KittyTune"`
- macOS : monte le DMG et remplace `/Applications/KittyTune.app` par celui du DMG (`ditto`).
- Linux : `sudo dpkg -i` / `sudo dnf install` (ou `zypper`) / `sudo pacman -U` du paquet 1.9.0 ; AppImage : remplace le fichier.

Vérifie (obligatoire) :
- [ ] une seule installation KittyTune, en version 1.9.0 (Windows : une seule entrée « KittyTune » dans
      `HKCU`/`HKLM\Software\Microsoft\Windows\CurrentVersion\Uninstall`, version 1.9.0) ;
- [ ] lancée normalement (**sans** la variable de l'étape 4), la 1.9.0 démarre et l'utilisateur retrouve ses
      réglages et sa playlist ;
- [ ] tant qu'aucune 2.x n'est publiée sur GitHub, aucun écran de migration ne s'affiche.

Ferme complètement la 1.9.0.

### Étape 4 — 1.9.0 → 2.x par l'écran de migration

1. Sers l'installeur 2.x en local. Dans `kt-validation/feed/`, copie l'installeur 2.x de ce système et écris
   `releases.json` (même format que l'API GitHub) :

   ```json
   [{
     "tag_name": "v<VERSION 2.x>",
     "name": "v<VERSION 2.x>",
     "draft": false,
     "prerelease": false,
     "html_url": "https://github.com/alan7383/KittyTuneDesktop/releases",
     "assets": [{
       "name": "<nom exact du fichier>",
       "url": "http://127.0.0.1:8765/<nom exact du fichier>",
       "browser_download_url": "http://127.0.0.1:8765/<nom exact du fichier>",
       "content_type": "application/octet-stream",
       "size": <taille en octets>
     }]
   }]
   ```

   Garde le nom de l'installeur tel que l'updater le sélectionne : `.msi` (Windows), `-x64.dmg` / `-arm64.dmg`
   (macOS), `_amd64.deb`, `.x86_64.rpm`, `-x86_64.pkg.tar.zst`, `-x86_64.AppImage` (ou `arm64`/`aarch64`).
   Lance le serveur en arrière-plan : `python3 -m http.server 8765 --bind 127.0.0.1 --directory kt-validation/feed`.

2. Lance la 1.9.0 avec `KITTYTUNE_UPDATE_FEED=http://127.0.0.1:8765/releases.json` :
   - Windows (PowerShell) : `$env:KITTYTUNE_UPDATE_FEED='http://127.0.0.1:8765/releases.json'; & "$env:LOCALAPPDATA\KittyTune\KittyTune.exe"`
   - macOS : `KITTYTUNE_UPDATE_FEED=http://127.0.0.1:8765/releases.json /Applications/KittyTune.app/Contents/MacOS/KittyTune &`
   - Linux : `KITTYTUNE_UPDATE_FEED=http://127.0.0.1:8765/releases.json /opt/kitty-tune/bin/KittyTune &`
     (AppImage : lance le fichier `.AppImage` avec la variable).

3. Demande à l'utilisateur de confirmer :
   - [ ] (obligatoire) l'écran « KittyTune devient 100 % natif » s'affiche au démarrage, lisible, sans texte coupé
         ni clé brute (`native_migration_…`), dans la langue de l'app ;
   - [ ] (obligatoire) « Plus tard » le ferme ; il revient au lancement suivant (relance avec la variable) ;
   - puis de cliquer « Passer à KittyTune 2.0 », d'attendre « Redémarrer et terminer » (Linux : accepter la demande
     de mot de passe) et de cliquer dessus.

4. Attends que KittyTune 2.x se rouvre tout seul (jusqu'à 2 minutes ; Windows peut afficher une fenêtre MSI).

### Étape 5 — Vérifications après migration

Obligatoires, tous les OS :
- [ ] KittyTune s'est **rouvert tout seul**, en 2.x (version dans « À propos » ou `version.txt` / `Info.plist` / paquet) ;
- [ ] le processus en cours est **natif**, sans JVM chargée :
      Windows `(Get-Process KittyTune).Modules | ? ModuleName -match '^jvm\.dll$'` vide ;
      macOS `vmmap <pid> | grep -i libjvm` vide ; Linux `grep -i libjvm /proc/<pid>/maps` vide ;
- [ ] **données conservées** : l'utilisateur retrouve ses réglages et sa playlist ; tous les fichiers notés à
      l'étape 2 sont toujours dans le dossier Données ;
- [ ] **aucun runtime Java** de KittyTune ne reste sur le disque (pas de `runtime\`/`app\*.jar` dans l'ancien
      dossier Windows, pas de `Contents/runtime` dans le `.app`, pas de `/opt/kitty-tune/lib/runtime`) ;
- [ ] **restes JVM supprimés** : les entrées de `~/.javacpp/cache` et `~/.skiko` créées par KittyTune ont disparu
      (comparer à l'état « avant » ; une entrée d'une autre application doit, elle, être restée) ;
- [ ] relancer KittyTune depuis le menu / Launchpad / l'icône habituelle ouvre la 2.x ;
- [ ] relancer la 2.x avec `KITTYTUNE_UPDATE_FEED` n'affiche **pas** l'écran de migration et ne propose pas de mise à jour.

Windows, obligatoires :
- [ ] l'ancien dossier `%LOCALAPPDATA%\KittyTune` n'existe plus, et `%APPDATA%\KittyTune` + `%LOCALAPPDATA%\KittyTuneCache` existent toujours ;
- [ ] une seule entrée KittyTune dans les programmes installés, en 2.x ;
- [ ] chaque raccourci noté à l'étape 2 (Bureau, menu Démarrer, **épingle de la barre des tâches**) existe et ouvre
      la 2.x (cible = nouveau `KittyTune.exe`, qui existe) ;
- [ ] `kittytune_migration.log` se termine par `Migration finished.` sans ligne `Migration failed`.

macOS, obligatoires :
- [ ] `/Applications/KittyTune.app/Contents/MacOS/KittyTune` est un binaire Mach-O natif de la bonne architecture
      (`file`), et `Contents/runtime` n'existe pas ;
- [ ] aucun dossier `.kittytune-update.*` ne reste dans `/Applications` ;
- [ ] `update.log` ne contient pas `KittyTune update failed`.

Linux, obligatoires :
- [ ] le paquet installé est en 2.x (`dpkg -s kitty-tune` / `rpm -q kitty-tune` / `pacman -Q kitty-tune`) et il n'y en a qu'un ;
- [ ] `/opt/kitty-tune/KittyTune` est un ELF natif ; `/opt/kitty-tune/lib/runtime` n'existe pas ;
- [ ] l'entrée `.desktop` de KittyTune pointe vers un exécutable qui existe ;
- [ ] AppImage : le fichier `.AppImage` d'origine (même chemin) contient maintenant la 2.x (même taille / même
      `sha256sum` que l'AppImage 2.x téléchargée) et aucune copie ne traîne dans le dossier temporaire.

À noter dans le rapport sans bloquer : liens `kittytune://` et `sc://` (s'ouvrent-ils dans la 2.x ?), associations
de fichiers audio, temps total de la migration, mémoire de la 2.x fenêtre ouverte comparée à la 1.9.

### Étape 6 — Rapport

Arrête le serveur HTTP. Rends un rapport de cette forme :

```
## Validation 1.8 → 1.9 → 2.x — <OS, version, arch, type de paquet>
Builds : 1.8.0 (release), 1.9.0 (run <id>), <2.x> (run <id>)

| Étape | Vérification | Résultat | Preuve |
|---|---|---|---|
| 3 | une seule installation, 1.9.0 | PASS | … |
| … | … | PASS / FAIL / NON VÉRIFIÉ | commande + sortie courte |

Problèmes trouvés : <liste, avec extraits de logs>
Verdict : VALIDÉ  |  NON VALIDÉ (<raisons>)
```

**VALIDÉ** uniquement si toutes les vérifications obligatoires sont PASS. Propose ensuite de restaurer la
sauvegarde de l'étape 0.
