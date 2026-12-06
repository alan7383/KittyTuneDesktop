# Pacstall

`kittytune-deb.pacscript` uses Pacstall's `-deb` package support to install the
official **1.9.0 Debian package**, with separate sources and SHA-256 checksums
for amd64 and arm64. Pacstall delegates Debian dependency handling to the
package manager; no dependencies are guessed or vendored here.

## Install locally

With Pacstall installed, from the project root:

```bash
pacstall -I ./packaging/pacstall/kittytune-deb.pacscript
pacstall -R kittytune-deb
```

The downloaded package installs as `kitty-tune` (`gives`); the recipe conflicts
with a separate installation of that same package. Review Pacstall's proposed
replacement before proceeding if you installed the deb manually. Settings and
downloaded music stay in the normal user directories after removal.
Quit KittyTune before upgrading, and let Pacstall manage its version instead
of mixing package-manager updates with the in-app updater.

The **1.9.0 release's actual dependencies** include t64 library names, such as
`libasound2t64` and `libpng16-16t64`. Use a distribution whose apt repositories
can resolve those dependencies (for example Ubuntu 24.04 or Debian 13); this
recipe does not make the binary compatible with older distributions. apt must
reject incompatible systems rather than forcing installation.

## Submit and update

Copy the recipe to
`packages/kittytune-deb/kittytune-deb.pacscript` in a fork of
[pacstall/pacstall-programs](https://github.com/pacstall/pacstall-programs).
Set the recipe's maintainer metadata to the person who agrees to maintain it,
run the repository's current pacscript checks and test on supported Debian/
Ubuntu hosts before opening the catalog PR. This upstream recipe is not a
Pacstall catalog listing yet.

For each release, update `pkgver` and **both** architecture checksums, and
inspect each deb's `Package`, `Version`, `Architecture` and `Depends` fields.
The architecture-specific source/checksum arrays must stay paired. Do not add
build/install functions for this `-deb` recipe or ignore the embedded dependency
metadata.

## Verification

Bash syntax passes. Both official debs were downloaded and their SHA-256 values
independently matched against release metadata. Their package names, versions
and architecture fields were inspected with `dpkg-deb`; each architecture's
expanded recipe URL and hash matches that asset. No system package was installed.
A real Pacstall installation and dependency resolution remain pending.

Reference: [pacscript variables](https://wiki.rhinolinux.org/dev/pacstall-101/Variables).
