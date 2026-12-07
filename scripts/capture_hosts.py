#!/usr/bin/env python3
"""Temporary USB-tethered HTTPS CONNECT logger/blocker via `adb reverse`."""

import argparse
import select
import socket
import threading
import time
from pathlib import Path
from urllib.parse import urlsplit


def pipe(a: socket.socket, b: socket.socket) -> None:
    try:
        while True:
            ready, _, _ = select.select([a, b], [], [], 30)
            if not ready:
                break
            for sock in ready:
                data = sock.recv(65536)
                if not data:
                    return
                (b if sock is a else a).sendall(data)
    except OSError:
        pass
    finally:
        for sock in (a, b):
            try:
                sock.close()
            except OSError:
                pass


def handle_client(client: socket.socket, block_patterns: list[str], log_fn) -> None:
    try:
        req = client.recv(8192)
        if not req:
            client.close()
            return
        first_line = req.split(b"\r\n", 1)[0].decode("latin1", "ignore")
        parts = first_line.split()
        if len(parts) < 2:
            client.close()
            return

        method, target = parts[0].upper(), parts[1]
        if method == "CONNECT":
            host, _, port_s = target.partition(":")
            port = int(port_s or 443)
        else:
            parsed = urlsplit(target)
            host = parsed.hostname or ""
            port = parsed.port or 80

        if not host:
            client.close()
            return

        if any(p in host.lower() for p in block_patterns):
            log_fn(f"BLOCK {host}:{port}")
            client.sendall(b"HTTP/1.1 403 Forbidden\r\nContent-Length: 0\r\n\r\n")
            client.close()
            return

        log_fn(f"ALLOW {host}:{port}")
        remote = socket.create_connection((host, port), timeout=15)
        if method == "CONNECT":
            client.sendall(b"HTTP/1.1 200 Connection Established\r\n\r\n")
        else:
            remote.sendall(req)
        pipe(client, remote)
    except OSError:
        try:
            client.close()
        except OSError:
            pass


def main() -> None:
    parser = argparse.ArgumentParser(description="Capture/filter Android CONNECT hosts over ADB")
    parser.add_argument("--port", type=int, default=8888)
    parser.add_argument("--duration", type=float, default=30.0)
    parser.add_argument("--log", type=Path, default=None)
    parser.add_argument("--block", nargs="*", default=[])
    args = parser.parse_args()

    lock = threading.Lock()
    patterns = [p.lower() for p in args.block]

    def log_fn(msg: str) -> None:
        line = f"[{time.strftime('%H:%M:%S')}] {msg}"
        with lock:
            print(line, flush=True)
            if args.log:
                with args.log.open("a", encoding="utf-8") as f:
                    f.write(line + "\n")

    if args.log:
        args.log.parent.mkdir(parents=True, exist_ok=True)
        args.log.write_text("", encoding="utf-8")

    srv = socket.socket(socket.AF_INET, socket.SOCK_STREAM)
    srv.setsockopt(socket.SOL_SOCKET, socket.SO_REUSEADDR, 1)
    srv.bind(("127.0.0.1", args.port))
    srv.listen(128)
    srv.settimeout(1.0)
    log_fn(f"Listening on 127.0.0.1:{args.port} for {args.duration}s")

    deadline = time.time() + args.duration
    while time.time() < deadline:
        try:
            client, _ = srv.accept()
            threading.Thread(
                target=handle_client, args=(client, patterns, log_fn), daemon=True
            ).start()
        except socket.timeout:
            continue

    srv.close()
    log_fn("Stopped")


if __name__ == "__main__":
    main()
