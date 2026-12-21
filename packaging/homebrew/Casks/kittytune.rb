cask "kittytune" do
  arch arm: "arm64", intel: "x64"

  version "2.2.0"
  sha256 arm:   "311c884acb354fa49fbe415e349cd079b9d6ddd1f890ee41cb33d7c037e12117",
         intel: "c7c8526b0351b0d7bc9c3543ac1a804eb70226ca379ab741edc63c0f517d4aa2"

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
