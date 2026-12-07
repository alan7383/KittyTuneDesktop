cask "kittytune" do
  arch arm: "arm64", intel: "x64"

  version "2.0.0"
  sha256 arm:   "8266568319bf07b8a228a04842dea070bc6c0398e05e93e5f56a7852c08e153e",
         intel: "45e131e1bd573cd4e8362cc2cee2d6e7496ffc5245cf999d20f0fe7c07d6dd79"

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

        release["tag_name"]&.match(regex)&.captures&.first
      end
    end
  end

  # Native media helpers are built for macOS 12 or later.
  depends_on macos: ">= :monterey"

  app "KittyTune.app"

  zap trash: [
    "~/.cache/KittyTuneCache",
    "~/.config/KittyTune",
  ]
end
