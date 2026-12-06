cask "kittytune" do
  arch arm: "arm64", intel: "x64"

  version "1.9.0"
  sha256 arm:   "6fe1c3303f198a5b07c847bae8f746d4102fb20f9f11b5cd0bc0cfbb217b693e",
         intel: "a5a65621076c6c007557b666b65b1afae4d59afb67fb44dda01d2bce9323c039"

  url "https://github.com/alan7383/KittyTuneDesktop/releases/download/v#{version}/KittyTune-#{version}-#{arch}.dmg"
  name "KittyTune"
  desc "Music player with SoundCloud integration and synchronized lyrics"
  homepage "https://github.com/alan7383/KittyTuneDesktop"

  livecheck do
    url :url
    strategy :github_latest
  end

  # Native media helpers are built for macOS 12 or later.
  depends_on macos: ">= :monterey"

  app "KittyTune.app"

  zap trash: [
    "~/.cache/KittyTuneCache",
    "~/.config/KittyTune",
  ]
end
