# Maintainer: alan7383 <https://github.com/alan7383/KittyTuneDesktop>
pkgname=kitty-tune-bin
pkgver=1.8.0
pkgrel=1
pkgdesc="KittyTune Desktop Music Player"
arch=('x86_64' 'aarch64')
url="https://github.com/alan7383/KittyTuneDesktop"
license=('custom')
# A GraalVM native executable: no Java runtime needed.
depends=('hicolor-icon-theme' 'alsa-lib' 'gtk3' 'dbus')
provides=('kitty-tune')
conflicts=('kitty-tune')
options=('!strip')
source_x86_64=("https://github.com/alan7383/KittyTuneDesktop/releases/download/v${pkgver}/kitty-tune-${pkgver}-1-x86_64.pkg.tar.zst")
source_aarch64=("https://github.com/alan7383/KittyTuneDesktop/releases/download/v${pkgver}/kitty-tune-${pkgver}-1-aarch64.pkg.tar.zst")
noextract=("kitty-tune-${pkgver}-1-${CARCH}.pkg.tar.zst")
sha256sums_x86_64=('SKIP')
sha256sums_aarch64=('SKIP')

package() {
    bsdtar -xf "kitty-tune-${pkgver}-1-${CARCH}.pkg.tar.zst" -C "${pkgdir}" --exclude .PKGINFO
}
