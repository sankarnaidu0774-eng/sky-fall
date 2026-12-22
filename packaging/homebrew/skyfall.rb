# Homebrew cask template, filled at release: the Release workflow sets `version`
# and `sha256` (the SHA-256 of SkyFall-macOS.dmg as listed in SHA256SUMS) and
# attaches the filled skyfall.rb to the release. The zero placeholder below
# never matches a real download, so an unfilled cask fails closed.
cask "skyfall" do
  version "0.0.0"
  sha256 "0000000000000000000000000000000000000000000000000000000000000000"

  url "https://github.com/walidboulanouar/skyfall/releases/download/v#{version}/SkyFall-macOS.dmg",
      verified: "github.com/walidboulanouar/skyfall/"
  name "SkyFall"
  desc "Open-source voice and screen agent that clicks and types in your apps"
  homepage "https://skyfall.run/"

  livecheck do
    url :url
    strategy :github_latest
  end

  depends_on arch: :arm64
  depends_on macos: ">= :sonoma"

  app "SkyFall.app"

  zap trash: [
    "~/.config/skyfall",
    "~/.skyfall",
    "~/Library/Application Support/SkyFall",
    "~/Library/Logs/SkyFall",
    "~/Library/Preferences/ai.skyfall.app.plist",
  ]

  caveats <<~EOS
    SkyFall is not notarized yet. The first time you open it, macOS blocks it:
    open System Settings > Privacy & Security and click Open Anyway.
  EOS
end
