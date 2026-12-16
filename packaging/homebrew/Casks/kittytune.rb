cask "kittytune" do
  arch arm: "arm64", intel: "x64"

  version "2.1.0"
  sha256 arm:   "63e70c52ea3c370d04695055f9cb43be7e61dc825148190bac1e5a23047f60ee",
         intel: "58d5736c6cb172d63586d323b378bf1c23b97788446d419862c0fdfad86a7a94"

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
