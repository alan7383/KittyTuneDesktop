#!/usr/bin/env python3
"""Exercise the shipped launcher/runtime, not the build machine's full JDK.

Local Hyprland session: python3 scripts/check-linux-dbus.py /path/to/KittyTune
CI: dbus-run-session -- xvfb-run -a python3 scripts/check-linux-dbus.py \
    /path/to/opt/kitty-tune --private-watcher
Requires python3-dbus, python3-gi and playerctl; never uses the user's profile.
"""

import argparse
import os
from pathlib import Path
import signal
import subprocess
import tempfile
import threading
import time
import traceback
import wave

import dbus
import dbus.service
from dbus.mainloop.glib import DBusGMainLoop
from dbus.mainloop import NULL_MAIN_LOOP
from gi.repository import GLib


WATCHER = "org.kde.StatusNotifierWatcher"
MPRIS = "org.mpris.MediaPlayer2.kittytune"
PLAYER = "org.mpris.MediaPlayer2.Player"
PROPS = "org.freedesktop.DBus.Properties"


class Watcher(dbus.service.Object):
    def __init__(self, bus):
        self.name = dbus.service.BusName(WATCHER, bus, do_not_queue=True)
        super().__init__(bus, "/StatusNotifierWatcher")
        self.items = []

    @dbus.service.method(WATCHER, in_signature="s", out_signature="", sender_keyword="sender")
    def RegisterStatusNotifierItem(self, service, sender=None):
        entry = str(service)
        if entry.startswith("/") and sender is not None:
            entry = str(sender) + entry
        self.items.append(entry)


def find_sni_service(client, pid, watcher):
    prefix = f"org.kde.StatusNotifierItem-{pid}"
    if watcher is not None:
        items = list(watcher.items)
    else:
        # Some real watchers expose malformed introspection XML. Properties has
        # a standard signature, so no introspection is needed for this call.
        props = dbus.Interface(client.get_object(WATCHER, "/StatusNotifierWatcher", introspect=False), PROPS)
        items = [str(item) for item in props.Get(WATCHER, "RegisteredStatusNotifierItems", signature="ss")]
    for item in items:
        service = item.split("/", 1)[0]
        if service == prefix or service.startswith(prefix + "-"):
            path = "/" + item.split("/", 1)[1] if "/" in item else "/StatusNotifierItem"
            return service, path
    if watcher is not None and items:
        bus_obj = dbus.Interface(client.get_object("org.freedesktop.DBus", "/org/freedesktop/DBus"), "org.freedesktop.DBus")
        for name in bus_obj.ListNames():
            name = str(name)
            if name == prefix or name.startswith(prefix + "-"):
                return name, "/StatusNotifierItem"
    return None


def eventually(check, timeout=60):
    deadline = time.monotonic() + timeout
    while time.monotonic() < deadline:
        if check():
            return
        time.sleep(0.2)
    raise AssertionError("Timed out waiting for " + check.__doc__)


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("app", type=Path, help="the installed app folder (the native KittyTune executable at its root)")
    parser.add_argument("--private-watcher", action="store_true", help="use only inside dbus-run-session")
    parser.add_argument("--playback", action="store_true", help="also test playback/seek on a desktop with audio output")
    parser.add_argument("--log", type=Path, default=Path("build/reports/linux-dbus.log"))
    args = parser.parse_args()
    app = args.app.resolve()
    executable = app / "KittyTune"
    if not executable.is_file():
        raise AssertionError(f"No native KittyTune executable in {app}")
    # A native image has no Java runtime to inspect: D-Bus authentication is exercised by the checks below.
    print("PASS: native executable present", flush=True)

    DBusGMainLoop(set_as_default=True)
    bus = dbus.SessionBus()
    if args.private_watcher:
        if bus.name_has_owner(WATCHER):
            raise RuntimeError("--private-watcher requires an isolated session bus")
        watcher = Watcher(bus)
    else:
        if not bus.name_has_owner(WATCHER):
            raise RuntimeError("No StatusNotifierWatcher in this desktop session")
        watcher = None
    if bus.name_has_owner(MPRIS):
        raise RuntimeError("Close the running KittyTune before checking the package")

    loop = GLib.MainLoop()
    failures = []
    args.log.parent.mkdir(parents=True, exist_ok=True)
    with tempfile.TemporaryDirectory(prefix="kittytune-dbus-") as profile, args.log.open("w") as log:
        env = os.environ.copy()
        env.update(HOME=profile, APPDATA=profile + "/config", LOCALAPPDATA=profile + "/cache",
                   XDG_CONFIG_HOME=profile + "/config", XDG_CACHE_HOME=profile + "/cache",
                   XDG_DATA_HOME=profile + "/data")
        # The embedded JVM reads user.home independently from HOME on Linux.
        env["JAVA_TOOL_OPTIONS"] = "-Duser.home=" + profile
        # Do not let a developer's JDK or library overrides mask a broken package.
        for key in ("JAVA_HOME", "JDK_HOME", "CLASSPATH", "LD_LIBRARY_PATH", "_JAVA_OPTIONS", "JDK_JAVA_OPTIONS"):
            env.pop(key, None)
        # Reading real metadata exercises the packaged tag readers and their reflected
        # enums too. A service that exports correctly but never loads a track is insufficient.
        audio = Path(profile) / "dbus-verification.wav"
        with wave.open(str(audio), "wb") as wav:
            wav.setnchannels(2)
            wav.setsampwidth(2)
            wav.setframerate(44100)
            wav.writeframes(bytes(44100 * 4 * 30))
        process = subprocess.Popen([str(executable), f"-Duser.home={profile}", str(audio)], env=env,
                                   stdout=log, stderr=log, start_new_session=True)

        def verify():
            try:
                # This worker only makes blocking calls. Keep its connection off GLib's
                # main-thread dispatcher so closing it cannot race a dispatch callback.
                client = dbus.bus.BusConnection(os.environ["DBUS_SESSION_BUS_ADDRESS"], mainloop=NULL_MAIN_LOOP)
                sni_target = [None]

                def exported():
                    """packaged app to export MPRIS and register its tray item"""
                    if process.poll() is not None:
                        raise AssertionError(f"Launcher exited with {process.returncode}")
                    sni_target[0] = find_sni_service(client, process.pid, watcher)
                    return client.name_has_owner(MPRIS) and sni_target[0] is not None

                eventually(exported)
                sni_service, sni_path = sni_target[0]
                root = client.get_object(MPRIS, "/org/mpris/MediaPlayer2")
                props = dbus.Interface(root, PROPS)
                assert str(props.Get("org.mpris.MediaPlayer2", "Identity")) == "KittyTune"

                def metadata_loaded():
                    """silent WAV metadata to appear through MPRIS"""
                    metadata = props.Get(PLAYER, "Metadata")
                    return str(metadata.get("xesam:title", "")) == "dbus-verification"

                eventually(metadata_loaded, 30)
                metadata = props.Get(PLAYER, "Metadata")
                assert abs(int(metadata["mpris:length"]) - 30_000_000) < 100_000
                print("PASS: real WAV metadata and duration from packaged tag readers", flush=True)
                player = dbus.Interface(root, PLAYER)
                player.Pause()
                props.Set(PLAYER, "Volume", dbus.Double(0.37))

                def volume_changed():
                    """MPRIS and playerctl to observe the player's volume update"""
                    exit_code = process.poll()
                    if exit_code is not None:
                        raise AssertionError(f"Launcher exited with {exit_code}")
                    if abs(float(props.Get(PLAYER, "Volume")) - 0.37) >= 0.01:
                        return False
                    result = subprocess.check_output(["playerctl", "-p", "kittytune", "volume"],
                                                     text=True, timeout=5)
                    return abs(float(result.strip()) - 0.37) < 0.01

                eventually(volume_changed, 10)
                print("PASS: MPRIS properties, Pause, volume round-trip and playerctl", flush=True)

                if args.playback:
                    for index in range(40):
                        target = (index % 10) / 10.0
                        props.Set(PLAYER, "Volume", dbus.Double(target))

                        def volume_settled():
                            """repeated volume commands to reach the player"""
                            return abs(float(props.Get(PLAYER, "Volume")) - target) < 0.01

                        eventually(volume_settled, 5)
                    props.Set(PLAYER, "Volume", dbus.Double(0.0))
                    player.Play()

                    def playing():
                        """real audio playback to start"""
                        return str(props.Get(PLAYER, "PlaybackStatus")) == "Playing"

                    eventually(playing, 10)
                    before = int(props.Get(PLAYER, "Position"))
                    time.sleep(1)
                    assert int(props.Get(PLAYER, "Position")) > before
                    player.Pause()

                    def paused():
                        """real audio playback to pause"""
                        return str(props.Get(PLAYER, "PlaybackStatus")) == "Paused"

                    eventually(paused, 10)
                    before = int(props.Get(PLAYER, "Position"))
                    time.sleep(0.5)
                    assert abs(int(props.Get(PLAYER, "Position")) - before) < 100_000
                    player.Seek(dbus.Int64(3_000_000))

                    def sought():
                        """real audio playback to seek"""
                        return int(props.Get(PLAYER, "Position")) >= before + 2_500_000

                    eventually(sought, 10)
                    print("PASS: 40 volume round-trips, Play, advancing Position, Pause, Seek", flush=True)

                item = client.get_object(sni_service, sni_path)
                item_props = dbus.Interface(item, PROPS)
                assert str(item_props.Get("org.kde.StatusNotifierItem", "Status")) == "Active"
                menu_path = str(item_props.Get("org.kde.StatusNotifierItem", "Menu")) or "/StatusNotifierMenu"
                menu = dbus.Interface(client.get_object(sni_service, menu_path), "com.canonical.dbusmenu")
                revision, layout = menu.GetLayout(0, 1, dbus.Array([], signature="s"))
                children = layout[2]
                assert int(layout[0]) == 0 and len(children) > 0
                dbus.Interface(item, "org.kde.StatusNotifierItem").Activate(100, 100)
                clickable = [
                    int(child[0]) for child in children
                    if str(child[1].get("type", "")) != "separator" and bool(child[1].get("enabled", True))
                ]
                assert len(clickable) > 0
                # Earlier items are playback / show actions, avoiding the trailing Exit item.
                menu.Event(clickable[0], "clicked", dbus.Int32(0, variant_level=1), dbus.UInt32(0))
                print("PASS: tray watcher registration, properties, DBusMenu and Activate", flush=True)
                client.close()
            except BaseException:
                failures.append(traceback.format_exc())
            finally:
                GLib.idle_add(loop.quit)

        worker = threading.Thread(target=verify, daemon=True)
        worker.start()
        try:
            loop.run()
        finally:
            os.killpg(process.pid, signal.SIGTERM) if process.poll() is None else None
            try:
                process.wait(timeout=10)
            except subprocess.TimeoutExpired:
                os.killpg(process.pid, signal.SIGKILL)
                process.wait()
        if failures:
            print("\n".join(args.log.read_text(errors="replace").splitlines()[-80:]), flush=True)
            raise AssertionError(failures[0] + f"\nPackaged app log: {args.log.resolve()}")
    print(f"PASS: shipped Linux app D-Bus smoke test (log: {args.log})")


if __name__ == "__main__":
    main()
