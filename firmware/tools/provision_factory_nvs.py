#!/usr/bin/env python3
"""
Factory NVS Provisioning Generator untuk Smart Switch Sarama ESP32.

Menghasilkan kredensial unik kriptografis per unit untuk namespace NVS read-only `factory`:
  - serial  : nomor seri unit (mis. SRM-2026-0001)
  - bt_pin  : passkey BLE 6 digit acak
  - ota_tok : token autentikasi HTTP OTA / LAN API 32 hex char
  - ap_pass : kata sandi WPA2 SoftAP 12 karakter (alphanumeric aman)

Output:
  1. <out_dir>/<serial>_factory.csv  (siap di-generate ke .bin via ESP-IDF nvs_partition_gen.py)
  2. <out_dir>/<serial>_label.json   (data lengkap untuk cetak QR stiker bodi alat & QC log)

Contoh pemakaian:
  python provision_factory_nvs.py --serial SRM-2026-0001 --out ./factory_out
  python provision_factory_nvs.py --prefix SRM-2026 --count 10 --out ./factory_out
"""

import argparse
import csv
import json
import secrets
import string
from pathlib import Path
from urllib.parse import urlencode

SAFE_ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZabcdefghijkmnopqrstuvwxyz23456789"


def generate_unit_credentials(serial: str) -> dict:
    bt_pin = f"{secrets.randbelow(900000) + 100000:06d}"
    ota_tok = secrets.token_hex(16)  # 32 hex chars (128-bit entropy)
    ap_pass = "".join(secrets.choice(SAFE_ALPHABET) for _ in range(12))
    qr_query = urlencode({
        "serial": serial,
        "bt_pin": bt_pin,
        "ota_tok": ota_tok,
        "ap_pass": ap_pass,
    })
    return {
        "serial": serial,
        "bt_pin": bt_pin,
        "ota_tok": ota_tok,
        "ap_pass": ap_pass,
        "qr_payload": f"sarama://unit?{qr_query}",
    }


def write_nvs_csv(creds: dict, csv_path: Path) -> None:
    with csv_path.open("w", newline="", encoding="utf-8") as f:
        writer = csv.writer(f)
        writer.writerow(["key", "type", "encoding", "value"])
        writer.writerow(["factory", "namespace", "", ""])
        writer.writerow(["serial", "data", "string", creds["serial"]])
        writer.writerow(["bt_pin", "data", "string", creds["bt_pin"]])
        writer.writerow(["ota_tok", "data", "string", creds["ota_tok"]])
        writer.writerow(["ap_pass", "data", "string", creds["ap_pass"]])


def main() -> int:
    parser = argparse.ArgumentParser(
        description="Generate ESP32 factory NVS CSV & QR manifest per unit produksi."
    )
    parser.add_argument("--serial", help="Nomor seri tunggal (mis. SRM-2026-0001)")
    parser.add_argument("--prefix", default="SRM-2026", help="Prefix seri untuk batch")
    parser.add_argument("--start", type=int, default=1, help="Nomor urut awal batch")
    parser.add_argument("--count", type=int, default=1, help="Jumlah unit yang dibuat")
    parser.add_argument("--out", default="factory_out", help="Folder output")
    args = parser.parse_args()

    out_dir = Path(args.out)
    out_dir.mkdir(parents=True, exist_ok=True)

    serials = (
        [args.serial.strip()]
        if args.serial
        else [f"{args.prefix}-{args.start + i:04d}" for i in range(max(1, args.count))]
    )

    manifest = []
    for serial in serials:
        creds = generate_unit_credentials(serial)
        csv_path = out_dir / f"{serial}_factory.csv"
        json_path = out_dir / f"{serial}_label.json"
        write_nvs_csv(creds, csv_path)
        json_path.write_text(json.dumps(creds, indent=2) + "\n", encoding="utf-8")
        manifest.append(creds)
        print(f"[OK] {serial} -> {csv_path.name} | BT_PIN={creds['bt_pin']} | AP_PASS={creds['ap_pass']}")

    if len(manifest) > 1:
        batch_path = out_dir / "batch_manifest.json"
        batch_path.write_text(json.dumps(manifest, indent=2) + "\n", encoding="utf-8")
        print(f"[OK] Batch manifest ({len(manifest)} unit) -> {batch_path}")

    return 0


if __name__ == "__main__":
    raise SystemExit(main())
