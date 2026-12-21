#!/usr/bin/env python3
"""Run a CI command with a time limit and stop its process group on timeout."""
import os
import signal
import subprocess
import sys


def stop_group(process):
    try:
        os.killpg(process.pid, signal.SIGTERM)
    except ProcessLookupError:
        return
    try:
        process.wait(timeout=10)
    except subprocess.TimeoutExpired:
        pass
    try:
        os.killpg(process.pid, signal.SIGKILL)
    except ProcessLookupError:
        pass
    process.wait()


def interrupted(signum, _frame):
    raise SystemExit(128 + signum)


if len(sys.argv) < 3:
    raise SystemExit("Usage: run-with-timeout.py SECONDS COMMAND [ARG ...]")
seconds = float(sys.argv[1])
if seconds <= 0:
    raise SystemExit("Timeout must be positive")

process = subprocess.Popen(sys.argv[2:], start_new_session=True)
signal.signal(signal.SIGTERM, interrupted)
signal.signal(signal.SIGINT, interrupted)
try:
    result = process.wait(timeout=seconds)
except subprocess.TimeoutExpired:
    print(f"Command exceeded {seconds:g} seconds.", file=sys.stderr, flush=True)
    raise SystemExit(124)
finally:
    if process.poll() is None:
        stop_group(process)

raise SystemExit(result if result >= 0 else 128 - result)
