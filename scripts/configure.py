"""Create workspace-local credentials once, with owner-only permissions."""
import os
from pathlib import Path
import secrets

root = Path(__file__).resolve().parents[1]
target = root / ".env"
try:
    fd = os.open(target, os.O_WRONLY | os.O_CREAT | os.O_EXCL, 0o600)
except FileExistsError:
    raise SystemExit(".env already exists. The existing configuration was kept.")

with os.fdopen(fd, "w", encoding="utf-8") as env:
    env.write("LINUXCARE_USERNAME=operator\nLINUXCARE_DB_USER=linuxcare\n")
    for name in ("LINUXCARE_PASSWORD", "LINUXCARE_AGENT_TOKEN", "LINUXCARE_DB_PASSWORD"):
        env.write(f"{name}={secrets.token_urlsafe(32)}\n")
print("Created .env. Use its operator credentials to sign in.")
