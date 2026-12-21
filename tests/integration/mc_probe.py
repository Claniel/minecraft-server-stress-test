#!/usr/bin/env python3
"""Ask a local Minecraft server what server list websites see.

Two standard protocols, both answered by the server itself:
  ping   the Server List Ping (TCP), like the multiplayer screen and list sites
  query  the GameSpy4 query protocol (UDP, needs enable-query=true)

Only 127.0.0.1 is allowed: this is a test tool for your own server.
Standard library only.

  python3 mc_probe.py ping --port 25565
  python3 mc_probe.py query --port 25565
"""
import argparse
import json
import os
import socket
import struct
import sys

LOCAL = "127.0.0.1"


def _varint(value):
    out = b""
    value &= 0xFFFFFFFF
    while True:
        byte = value & 0x7F
        value >>= 7
        if value:
            out += bytes([byte | 0x80])
        else:
            return out + bytes([byte])


def _read_varint(sock):
    result = 0
    for shift in range(0, 35, 7):
        b = sock.recv(1)
        if not b:
            raise ConnectionError("connection closed")
        result |= (b[0] & 0x7F) << shift
        if not b[0] & 0x80:
            return result
    raise ValueError("varint too long")


def _recv_exact(sock, n):
    data = b""
    while len(data) < n:
        chunk = sock.recv(n - len(data))
        if not chunk:
            raise ConnectionError("connection closed")
        data += chunk
    return data


def ping(port, timeout=10):
    """The status JSON the server sends to the multiplayer screen."""
    with socket.create_connection((LOCAL, port), timeout=timeout) as sock:
        host = LOCAL.encode()
        body = _varint(0) + _varint(-1) + _varint(len(host)) + host + struct.pack(">H", port) + _varint(1)
        sock.sendall(_varint(len(body)) + body)
        sock.sendall(_varint(1) + _varint(0))
        _read_varint(sock)  # packet length
        if _read_varint(sock) != 0:
            raise ValueError("unexpected packet")
        size = _read_varint(sock)
        return json.loads(_recv_exact(sock, size).decode("utf-8"))


def query(port, timeout=10):
    """Full stat from the query protocol: a dict of values and the player names."""
    session = os.getpid() & 0x0F0F0F0F
    with socket.socket(socket.AF_INET, socket.SOCK_DGRAM) as sock:
        sock.settimeout(timeout)
        sock.sendto(b"\xfe\xfd\x09" + struct.pack(">i", session), (LOCAL, port))
        data, _ = sock.recvfrom(2048)
        token = int(data[5:].split(b"\x00")[0])
        sock.sendto(b"\xfe\xfd\x00" + struct.pack(">ii", session, token) + b"\x00\x00\x00\x00", (LOCAL, port))
        data, _ = sock.recvfrom(65535)
    body = data[5:]
    body = body[body.index(b"\x00\x80\x00") + 3:] if b"\x00\x80\x00" in body else body[11:]
    kv_part, _, players_part = body.partition(b"\x00\x00\x01player_\x00\x00")
    items = kv_part.split(b"\x00")
    values = {}
    for i in range(0, len(items) - 1, 2):
        values[items[i].decode("utf-8", "replace")] = items[i + 1].decode("utf-8", "replace")
    players = [p.decode("utf-8", "replace") for p in players_part.split(b"\x00") if p]
    return values, players


def main(argv=None):
    ap = argparse.ArgumentParser(description=__doc__.split("\n\n")[0])
    ap.add_argument("what", choices=("ping", "query"))
    ap.add_argument("--port", type=int, default=25565)
    args = ap.parse_args(argv)
    if args.what == "ping":
        status = ping(args.port)
        status.pop("favicon", None)
        print(json.dumps(status, indent=2))
    else:
        values, players = query(args.port)
        print(json.dumps({"values": values, "players": players}, indent=2))
    return 0


if __name__ == "__main__":
    sys.exit(main())
