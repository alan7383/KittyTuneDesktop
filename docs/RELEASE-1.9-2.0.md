# Sortie de la 1.9.0 puis de la 2.0.0 : ce qu'il faut faire, dans quel ordre

À lire en entier avant de publier la 1.9.0, la 2.0.0, ou un correctif de l'une ou l'autre. Ce fichier est écrit
pour l'agent (ou la personne) qui fera la sortie : il dit pourquoi l'ordre compte, ce qui est déjà en place, et
comment vérifier que les utilisateurs arrivent bien sur la 2.x.

## Le problème à résoudre

- Jusqu'à la 1.8.0, KittyTune est une app JVM. Son updater ne lit que `GET /releases/latest` sur GitHub et ne sait
  installer qu'un paquet JVM.
- La 2.x est native (Nucleus + GraalVM), avec d'autres emplacements d'installation et d'autres paquets. Une 1.8 ne
  sait pas l'installer.
- La **1.9.0 est un pont** : une app JVM que la 1.8 sait installer, et qui sait, elle, installer la 2.x (écran
  « KittyTune devient 100 % natif », puis updater de migration).

Le chemin réel d'un utilisateur est donc : **1.8 → 1.9 (mise à jour 1.x normale) → 2.x (écran de migration)**.
Si une 1.8 voyait la 2.0 comme « latest », elle essaierait de l'installer comme un paquet JVM et casserait.

## Branches

| Branche | Contenu | Version |
|---|---|---|
| `master` | Ligne native 2.x | `2.0.0` (build.gradle.kts) |
| `release/1.9` | Pont JVM 1.9 (ancien `master`, arrêté au 2 décembre 2026) | `1.9.0` |

Ne supprime pas `release/1.9` tant que des 1.x peuvent exister. Un correctif du pont se fait sur `release/1.9`
(tag `v1.9.1`…), un correctif de la 2.x sur `master` (tag `v2.0.1`…).

## Ce qui est déjà en place (à ne pas casser)

- **Drapeau « latest »** : depuis la 2.0.0 (5 décembre 2026), la 2.x prend « latest » (après la période de transition
  décrite plus bas) : le workflow
  `build-installers.yml` de `master` publie avec `make_latest: "true"`, comme celui de `release/1.9`. Décision
  assumée : une 1.8 qui lit `/releases/latest` voit la 2.x et ne sait pas l'installer ; il lui faut passer par la
  1.9 ou une installation manuelle.
- **Détection de la 2.x** : la 1.9 et la 2.x lisent `GET /releases?per_page=30` et prennent la plus haute version
  stable (`NativeMigration.pickNewestRelease`), sans se fier à « latest ». Une 2.x publiée sans « latest » est
  donc bien vue par la 1.9.
- **Noms des fichiers** : l'updater, l'AUR et Nix cherchent les mêmes noms qu'avant (`KittyTune-<v>-x64.msi`,
  `-x64.dmg` / `-arm64.dmg`, `_amd64.deb`, `.x86_64.rpm`, `-x86_64.pkg.tar.zst`, `-x86_64.AppImage`, et les
  variantes arm64/aarch64). Ne les renomme pas.
- **Épingle de la barre des tâches (Windows)** : chaque MSI passe par `packaging/windows/keep-taskbar-pin.ps1`
  (tâches MSI de `build.gradle.kts`, sur les deux branches). Sans lui, la mise à jour 1.8 → 1.9 désépingle KittyTune.
  `*.ps1` est dans `.gitignore` : un nouveau script s'ajoute avec `git add -f`.
- **Pas d'AWT ni de JVM dans la 2.x** : le paquet Windows ne contient ni `jvm.dll`, ni `java.dll`, ni `awt.dll`,
  mais il **doit** contenir `jsound.dll` (le son). Voir `src/main/java/.../nativeimage/AwtWithoutNativeLibrary.java`.
- **AUR `kitty-tune-bin`** (maintenu par Felitendo) : depuis
  [Felitendo/PKGBUILDS#71](https://github.com/Felitendo/PKGBUILDS/pull/71) (fusionnée le 1er décembre 2026),
  `pkg.sh` prend la plus haute version stable, plus « latest », et le `PKGBUILD` sait installer le `.deb` 1.x comme
  le `.deb` 2.x. Une install AUR n'est jamais mise à jour par l'app : la 1.9 et la 2.x disent d'utiliser le helper AUR.
- **Nix** : `nix-release-update.yml` met à jour le paquet du flake à chaque release publiée (il tourne depuis
  `master`). La PR #165 (« keep releases installable during native migration », commit `f0ab6fcb`) est fusionnée :
  la publication de la 1.9 ne casse plus l'installation Nix pendant la migration.

## Avant de publier quoi que ce soit

1. Le protocole `docs/update-path-validation.md` doit être **VALIDÉ** sur chaque OS. État au 2 décembre 2026 :
   Windows x64 validé (rapport dans l'historique de la session). macOS et Linux : à faire (une VM macOS sans GPU
   lance l'app avec `SKIKO_RENDER_API=SOFTWARE`).
2. Les builds à publier sont ceux qui ont été validés : relance le workflow par tag, ne réutilise pas un artefact
   d'un autre commit.
3. Teste dans la 2.x, en plus du protocole : molette, frappe au clavier, son, copier-coller (lien et image),
   mini-player et Kitty Pets. Lance-la avec la sortie d'erreur redirigée et cherche `awt`, `UnsatisfiedLinkError`,
   `NoClassDefFoundError` : ces erreurs ne font pas planter l'app, elles cassent juste la fonction en silence.

## Ordre de sortie

### 1. Publier la 1.9.0 (depuis `release/1.9`)

```
git checkout release/1.9 && git pull
git tag v1.9.0 && git push origin v1.9.0
```

Le push du tag lance `build-installers.yml`, qui publie la release avec « latest ».

Vérifie :
- `gh api repos/alan7383/KittyTuneDesktop/releases/latest --jq .tag_name` → `v1.9.0` ;
- tous les fichiers attendus sont dans la release (Windows, macOS x64 + arm64, Linux x64 + arm64) ;
- une 1.8 installée propose bien la 1.9 et s'y met à jour (comportement 1.x normal) ;
- **tant qu'aucune 2.x n'est publiée**, la 1.9 n'affiche pas l'écran de migration.

Laisse passer un moment (quelques jours) : chaque 1.8 qui démarre passe en 1.9. Plus il y a de 1.9 au moment de
la 2.0, plus la migration est directe.

### 2. Publier la 2.0.0 (depuis `master`)

```
git checkout master && git pull
git tag v2.0.0 && git push origin v2.0.0
```

Vérifie :
- `releases/latest` est **toujours** `v1.9.0` pendant les premiers jours (le tag a été construit avec
  `make_latest: "true"` : `gh release edit v1.9.0 --latest` juste après la publication) ;
- la release `v2.0.0` existe, n'est ni brouillon ni prerelease, et contient tous les fichiers ;
- une 1.9 installée affiche l'écran de migration au démarrage, et « Passer à KittyTune 2.0 » aboutit (étapes 4-5
  du protocole) ;
- une 2.0 installée ne se propose rien à elle-même ;
- l'AUR passe en 2.0.0 (le bump de `pkgver` dépend de Felitendo / de son automatisation) et le paquet Nix pointe
  vers la 2.0.0.

### 3. Après

- Les correctifs 2.x se publient depuis `master` (`v2.0.1`…) et prennent « latest ».
- Un correctif du pont (`v1.9.1`) se publie depuis `release/1.9` : son workflow publie avec « latest », il faut
  donc remettre la 2.x en « latest » juste après (`gh release edit v2.x.y --latest`) ou passer `make_latest` à
  `"false"` sur `release/1.9` avant le tag.
- La 2.0.0 est publiée le 5 décembre 2026 sans garder « latest » : la 1.9.0 le garde quelques jours, le temps que
  les 1.8 passent par le pont (une 1.8 Windows qui installe directement la 2.x ne se relance pas et remet des
  raccourcis cassés). Vers le 9 décembre : `gh release edit v2.0.0 --latest`. Attention, d'ici là, une 2.0.x
  publiée depuis `master` prendrait « latest » toute seule.

## Valider sans publier

`KITTYTUNE_UPDATE_FEED=<url d'un releases.json>` fait lire à la 1.9 et à la 2.x un flux local au lieu de GitHub
(même format que l'API). C'est ce qu'utilise `docs/update-path-validation.md` pour tester la migration avant la
sortie.

## Où regarder dans le code

| Sujet | Fichier |
|---|---|
| Décision 1.x / 2.x, règles d'installation par OS | `data/NativeMigration.kt` (sur `release/1.9`) |
| Updater et migration Windows | `data/UpdateManager.kt`, `resources/updater/windows-install-support.ps1` |
| Nettoyage des restes JVM côté 2.x | `data/JvmLeftoverCleanup.kt` (sur `master`) |
| Épingle Windows | `packaging/windows/keep-taskbar-pin.ps1` |
| Publication et drapeau « latest » | `.github/workflows/build-installers.yml` (les deux branches) |
| Protocole de validation | `docs/update-path-validation.md` |
