# Full click-through of the native build, maximized window (1936x1048 incl. invisible borders).
# Coordinates come from screenshots of that layout. Shots named NNN-* are kept for review.
$u = 'C:\Users\alan\Tools\native-spike\ui.ps1'
function Go($x, $y, $name = 'tmp', $wait = 1200) { & $u -Do click -X $x -Y $y -Name $name -Wait $wait | Out-Null }
function Wheel($x, $y, $d, $name = 'tmp', $wait = 500) { & $u -Do wheel -X $x -Y $y -Delta $d -Name $name -Wait $wait | Out-Null }
function Key($k, $name = 'tmp', $wait = 500) { & $u -Do key -Text $k -Name $name -Wait $wait | Out-Null }
function Step($label) { Write-Output ("{0:HH:mm:ss} {1}" -f (Get-Date), $label) }

$home_ = @(100, 68); $explorer = @(104, 114); $recog = @(140, 160); $stats = @(138, 206); $pet = @(104, 252)
$bar = @{ lyrics = 1402; mini = 1452; petwin = 1500; panel = 1548; together = 1596 }; $barY = 984

Step 'library: liked tracks, play, scroll, next'
Go 90 480 '400-liked' 3000
Go 716 326 '401-play' 5000
Wheel 960 700 -25 '402-scroll' 1500
Go 1152 964 '403-next' 4000

Step 'right panel tabs'
Go 1720 120 '404-queue' 1500
Go 1796 120 '405-lyrics-tab' 1500
Go 1872 120 '406-effects' 1500
Go 1580 120 'tmp' 800

Step 'full player and lyrics'
Go 60 984 '407-fullplayer' 2500
Key esc
Go $bar.lyrics $barY '408-lyrics-center' 1800
Go 1444 70 '409-fullscreen' 2500
Go 1888 30 '410-fullscreen-exit' 2500
Go $bar.lyrics $barY 'tmp' 1200

Step 'sidebar pages'
foreach ($p in @(@('411-explorer', $explorer), @('412-recognition', $recog), @('413-stats', $stats), @('414-home', $home_))) {
    Go $p[1][0] $p[1][1] $p[0] 2500
    Wheel 960 600 -12 'tmp' 800
}

Step 'player bar buttons'
Go $bar.mini $barY '415-mini' 2000
Go $bar.mini $barY 'tmp' 1000
Go $bar.petwin $barY '416-petwin' 2000
Go $bar.petwin $barY 'tmp' 1000
Go $bar.panel $barY '417-panel-off' 1500
Go $bar.panel $barY '418-panel-on' 1500

Step 'settings: every tab and subpage'
$tabs = [ordered]@{ interface = @(282, 7); audio = @(336, 5); performance = @(390, 3); sources = @(444, 3); storage = @(498, 4); devices = @(552, 3); proxy = @(606, 2); other = @(660, 4) }
$ys = 236, 314, 392, 470, 548, 626, 704
$n = 420
foreach ($tab in $tabs.Keys) {
    $tabY, $count = $tabs[$tab]
    for ($s = 0; $s -lt $count; $s++) {
        Go $pet[0] $pet[1] 'tmp' 1200
        Go 540 $tabY 'tmp' 900
        Go 1000 $ys[$s] ("{0}-{1}-{2}" -f $n, $tab, $s) 1800
        foreach ($k in 1..3) { Wheel 1086 640 -8 'tmp' 400 }
        $n++
    }
}

Step 'search: SoundCloud then YouTube Music, play a YouTube track'
Go 960 76 'tmp' 800
& $u -Do type -Text 'daft punk' -Name 'tmp' | Out-Null
Key enter '460-search' 4000
Go 524 146 'tmp' 1200
Go 562 584 '461-ytm' 5000
Go 680 262 '462-yt-play' 10000

Step 'arcade'
$games = @(@('blocks', 384, 256), @('stack', 716, 256), @('ballblast', 1050, 256), @('mines', 384, 490), @('2048', 716, 490), @('snake', 1050, 490))
$g = 470
foreach ($game in $games) {
    Key esc; Key esc
    Go $home_[0] $home_[1] 'tmp' 1500
    Go 652 356 ("{0}-arcade" -f $g) 1500
    Go ($game[1] + 248) ($game[2] + 48) ("{0}-{1}" -f $g, $game[0]) 2000
    foreach ($k in 'space', 'left', 'up', 'right', 'down', 'space') { Key $k 'tmp' 200 }
    $g++
}
Key esc; Key esc

Step 'context menu, share card, cover viewer'
Go 90 480 'tmp' 3000
& $u -Do rclick -X 700 -Y 526 -Name '480-ctx' -Wait 1500 | Out-Null
Go 906 860 '481-card' 5000
Key esc
Go 556 256 '482-cover' 3000
Key esc

Step 'done'
