#!/usr/bin/env python3
"""Create local demo secrets without printing them or replacing existing settings."""
import os
import secrets
from pathlib import Path

path = Path(__file__).resolve().parent.parent / ".env"
values = {
    "SHUTTLE_DB_PASSWORD": secrets.token_hex(24),
    "SHUTTLE_DB_ROOT_PASSWORD": secrets.token_hex(24),
    "SHUTTLE_DEMO_PASSWORD": secrets.token_hex(24),
}
try:
    fd = os.open(path, os.O_WRONLY | os.O_CREAT | os.O_EXCL, 0o600)
except FileExistsError:
    print(".env already exists; left unchanged.")
else:
    with os.fdopen(fd, "w") as file:
        for key, value in values.items():
            file.write(f"{key}={value}\n")
    print("Created local .env with generated demo credentials.")
