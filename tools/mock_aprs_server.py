#!/usr/bin/env python3
"""A tiny, deliberately dumb APRS-IS server for local end-to-end testing.

Listens on 127.0.0.1:14580, sends a banner, verifies the APRS-IS passcode,
and prints every login and packet line. It never forwards anything anywhere.
"""
import socket
import sys
import threading
import time

HOST = "127.0.0.1"
PORT = 14580


def passcode(call: str) -> int:
    call = call.strip().upper().split("-")[0]
    value = 0x73E2
    for i in range(0, len(call), 2):
        value ^= ord(call[i]) << 8
        if i + 1 < len(call):
            value ^= ord(call[i + 1])
    return value & 0x7FFF


def handle(conn: socket.socket, addr) -> None:
    print(f"CONNECT {addr}", flush=True)
    try:
        conn.settimeout(30)
        conn.sendall(b"# aprsc 2.1.8 local-test\r\n")
        stream = conn.makefile("rwb", buffering=0)
        login = stream.readline().decode("utf-8", "replace").rstrip("\r\n")
        if not login:
            print("LOGIN empty", flush=True)
            return
        print(f"LOGIN {login}", flush=True)
        parts = login.split()
        call = parts[1] if len(parts) > 1 else ""
        supplied = parts[3] if len(parts) > 3 and parts[2] == "pass" else ""
        expected = passcode(call)
        try:
            ok = int(supplied) == expected
        except ValueError:
            ok = False
        verdict = "verified" if ok else "unverified"
        print(f"AUTH {call} expected={expected} supplied={supplied} {verdict}", flush=True)
        stream.write(f"# logresp {call} {verdict}, server LOCAL-TEST\r\n".encode())
        if not ok:
            time.sleep(0.2)
            return
        conn.settimeout(10)
        packet = stream.readline().decode("utf-8", "replace").rstrip("\r\n")
        if packet:
            print(f"PACKET {packet}", flush=True)
        else:
            print("NO_PACKET", flush=True)
    except Exception as exc:  # noqa: BLE001 - test server, show everything
        print(f"ERROR {type(exc).__name__}: {exc}", flush=True)
    finally:
        try:
            conn.close()
        except OSError:
            pass
        print(f"CLOSE {addr}", flush=True)


def main() -> int:
    server = socket.socket(socket.AF_INET, socket.SOCK_STREAM)
    server.setsockopt(socket.SOL_SOCKET, socket.SO_REUSEADDR, 1)
    server.bind((HOST, PORT))
    server.listen(8)
    print(f"READY {HOST}:{PORT}", flush=True)
    try:
        while True:
            conn, addr = server.accept()
            threading.Thread(target=handle, args=(conn, addr), daemon=True).start()
    except KeyboardInterrupt:
        return 0
    finally:
        server.close()


if __name__ == "__main__":
    sys.exit(main())
