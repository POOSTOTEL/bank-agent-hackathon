"""QR code of the demo stand link for the iPad screen.

python tools/demo-stand/make_qr.py --domain 203-0-113-10.sslip.io --key <DEMO_ACCESS_KEY> [--out DIR]

Writes qr.svg and qr.png (for the slide and for full screen on the iPad) and prints the link.
"""
import argparse
from pathlib import Path

import segno

# Large modules: the code is scanned from several metres off an iPad screen.
PNG_SCALE = 24
BORDER_MODULES = 4


def stand_link(domain: str, key: str) -> str:
    return f"https://{domain}/?k={key}"


def main() -> None:
    parser = argparse.ArgumentParser(description="QR-код ссылки на демо-стенд")
    parser.add_argument("--domain", required=True, help="DEMO_DOMAIN из .env стенда")
    parser.add_argument("--key", required=True, help="DEMO_ACCESS_KEY из .env стенда")
    parser.add_argument("--out", type=Path, default=Path("."), help="каталог для qr.svg и qr.png")
    arguments = parser.parse_args()

    link = stand_link(arguments.domain, arguments.key)
    # Error correction level M keeps the code sparse enough for a phone camera at a distance.
    code = segno.make_qr(link, error="m")
    arguments.out.mkdir(parents=True, exist_ok=True)
    code.save(arguments.out / "qr.svg", scale=10, border=BORDER_MODULES)
    code.save(arguments.out / "qr.png", scale=PNG_SCALE, border=BORDER_MODULES)
    print(link)


if __name__ == "__main__":
    main()
