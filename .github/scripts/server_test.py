"""Starts a real Paper server with the plugin and runs its commands over RCON.

Usage: server_test.py <minecraft version> <plugin jar>
"""
import json
import pathlib
import shutil
import socket
import struct
import subprocess
import sys
import tempfile
import time
import urllib.request

AGENT = {"User-Agent": "inviter-ci (https://github.com/PauloGoncalves2002/inviter)"}
PORT = 25575
PASSWORD = "ci-only"


def get(url):
    return urllib.request.urlopen(urllib.request.Request(url, headers=AGENT), timeout=120).read()


def rcon(command):
    def packet(number, kind, text):
        body = struct.pack("<ii", number, kind) + text.encode() + b"\0\0"
        return struct.pack("<i", len(body)) + body

    def read(stream):
        size = struct.unpack("<i", stream.read(4))[0]
        data = stream.read(size)
        return struct.unpack("<i", data[:4])[0], data[8:-2].decode()

    with socket.create_connection(("127.0.0.1", PORT), 10) as connection:
        stream = connection.makefile("rb")
        connection.sendall(packet(1, 3, PASSWORD))
        assert read(stream)[0] == 1, "RCON login failed"
        connection.sendall(packet(2, 2, command))
        answer = read(stream)[1]
    print(f"> {command}\n{answer}", flush=True)
    return answer


def wait(what, check, seconds=30):
    end = time.time() + seconds
    while time.time() < end:
        if check():
            return
        time.sleep(1)
    raise AssertionError("Timed out: " + what)


def expect(text, answer):
    assert text in answer, f"expected {text!r} in {answer!r}"


def main():
    version, jar = sys.argv[1:]
    folder = pathlib.Path(tempfile.mkdtemp())
    builds = json.loads(get(f"https://fill.papermc.io/v3/projects/paper/versions/{version}/builds"))
    build = builds[0]
    print("Paper", version, "build", build["id"], build["channel"], flush=True)
    (folder / "paper.jar").write_bytes(get(build["downloads"]["server:default"]["url"]))
    data = folder / "plugins" / "Inviter"
    data.mkdir(parents=True)
    shutil.copy(jar, folder / "plugins")
    (data / "invite-log.json").write_text('{"OldFriend":"Alice on 2025-01-03 18:52:00"}')
    (folder / "eula.txt").write_text("eula=true\n")
    (folder / "server.properties").write_text(
        f"online-mode=false\nwhite-list=true\nenable-rcon=true\nrcon.port={PORT}\nrcon.password={PASSWORD}\n"
        "level-type=minecraft\\:flat\nview-distance=2\nsimulation-distance=2\n")
    log = folder / "output.txt"
    with log.open("w") as output:
        server = subprocess.Popen(["java", "-Xmx2G", "-jar", "paper.jar", "--nogui"], cwd=folder,
                                  stdin=subprocess.PIPE, stdout=output, stderr=subprocess.STDOUT)
    try:
        wait("server start", lambda: server.poll() is not None or "RCON running" in log.read_text(), 400)
        assert server.poll() is None, "the server stopped"

        expect("invited by Alice", rcon("invitecheck oldfriend"))
        rcon("invite NewFriend")
        whitelist = folder / "whitelist.json"
        wait("whitelist entry", lambda: whitelist.exists() and "NewFriend" in whitelist.read_text())
        wait("invite record", lambda: "NewFriend" in (data / "invites.json").read_text())
        expect("invited by", rcon("invitecheck NewFriend"))
        expect("invited by", rcon("invite check NewFriend"))
        tree = rcon("invite tree")
        expect("OldFriend", tree)
        expect("NewFriend", tree)
        expect("not a valid player name", rcon("invite bad-name!"))
        expect("Usage", rcon("invite"))
        expect("no invite on record", rcon("invitecheck Stranger"))

        config = data / "config.yml"
        config.write_text(config.read_text().replace("language: en", "language: pt"))
        rcon("invite reload")
        expect("foi convidado por Alice", rcon("invitecheck OldFriend"))

        text = log.read_text()
        for line in text.splitlines():
            if "Inviter" in line and ("ERROR" in line or "Exception" in line):
                raise AssertionError(line)
        print("All server checks passed")
    except BaseException:
        print(log.read_text()[-15000:])
        raise
    finally:
        if server.poll() is None:
            server.stdin.write(b"stop\n")
            server.stdin.flush()
            try:
                server.wait(60)
            except subprocess.TimeoutExpired:
                server.kill()


if __name__ == "__main__":
    main()
