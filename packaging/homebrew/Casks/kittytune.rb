cask "kittytune" do
  arch arm: "arm64", intel: "x64"

  version "2.3.0"
  sha256 arm:   "38598c8789eaae6a92744a0445b87bfda4b89eb0681655c8bec79a8535dcdfff",
         intel: "5d6a49b7971b5d4ebca0beab6f4ae7d5a857ae8c92e5ecc3c007ae375c454b92"

  url "https://github.com/alan7383/KittyTuneDesktop/releases/download/v#{version}/KittyTune-#{version}-#{arch}.dmg"
  name "KittyTune"
  desc "Music player with SoundCloud integration and synchronized lyrics"
  homepage "https://github.com/alan7383/KittyTuneDesktop"

  livecheck do
    url :url
    regex(/^v?(\d+\.\d+\.\d+)$/i)
    strategy :github_releases do |json, regex|
      json.filter_map do |release|
        next if release["draft"] || release["prerelease"]

        release["tag_name"]&.[](regex, 1)
      end
    end
  end

  # Native media helpers are built for macOS 12 or later.
  depends_on macos: :monterey

  app "KittyTune.app"

  zap trash: [
    "~/.cache/KittyTuneCache",
    "~/.config/KittyTune",
  ]
end
