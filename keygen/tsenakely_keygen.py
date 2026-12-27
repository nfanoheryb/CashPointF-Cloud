#!/usr/bin/env python3
"""
Tsenakely Offline License Key Generator (Keygen V3 with ID Mpanjifa)
Plans:
  1) 1 Volana (1V)    - 30 andro
  2) 3 Volana (3V)    - 90 andro
  3) 1 Taona  (1T)    - 365 andro
  4) Mandrakizay (MK) - Tsy misy fetrany

Uses:
  1 -> Indray ampiasaina (locked to ID Mpanjifa)
  3 -> Azo ampiasaina 3 (locked to ID Mpanjifa or MULTI3 if ID is empty)
"""

import hashlib
import secrets
import sys

ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
SECRET_SALT = "TSENAKELY2026"
MULTI3_TARGET = "MULTI3"

PLANS = {
    "1": ("1V", "1 Volana (30 andro)"),
    "2": ("3V", "3 Volana (90 andro)"),
    "3": ("1T", "1 Taona (365 andro)"),
    "4": ("MK", "Mandrakizay"),
}


def normalize_id(raw_id: str) -> str:
    return "".join(ch for ch in raw_id.strip().upper() if ch.isalnum())


def compute_signature(tier_and_uses: str, target_id: str, nonce: str) -> str:
    payload = f"TSN-KEY-V3:{tier_and_uses.upper()}:{target_id.upper()}:{nonce.upper()}:{SECRET_SALT}"
    return hashlib.sha256(payload.encode("utf-8")).hexdigest().upper()[:6]


def generate_key(tier_code: str, max_uses: int, device_id: str = "") -> str:
    uses = 3 if max_uses >= 3 else 1
    clean_id = normalize_id(device_id)
    if clean_id:
        target = clean_id
    elif uses >= 3:
        target = MULTI3_TARGET
    else:
        raise ValueError("ID Mpanjifa is required for single-use (1) keys")

    nonce = "".join(secrets.choice(ALPHABET) for _ in range(4))
    tier_and_uses = f"{tier_code}{uses}"
    sig = compute_signature(tier_and_uses, target, nonce)
    return f"TSN-{tier_and_uses}-{nonce}-{sig}"


def main() -> None:
    if len(sys.argv) >= 3:
        plan_choice = sys.argv[1]
        uses_choice = int(sys.argv[2])
        device_id = sys.argv[3] if len(sys.argv) >= 4 else ""
        count = int(sys.argv[4]) if len(sys.argv) >= 5 else 1
    else:
        print("=== TSENAKELY KEYGEN ===")
        print("1) 1 Volana (30 andro)")
        print("2) 3 Volana (90 andro)")
        print("3) 1 Taona (365 andro)")
        print("4) Mandrakizay")
        plan_choice = input("Safidy (1-4): ").strip()
        uses_input = input("Fampiasana (1 sa 3): ").strip()
        uses_choice = 3 if uses_input == "3" else 1
        prompt_id = (
            "ID Mpanjifa (tsy maintsy fenoina): "
            if uses_choice == 1
            else "ID Mpanjifa (avelao foana raha fitaovana 3 rehetra): "
        )
        device_id = input(prompt_id).strip()
        count_input = input("Firy ny kaody hamboarina? [1]: ").strip()
        count = int(count_input) if count_input.isdigit() and int(count_input) > 0 else 1

    if plan_choice not in PLANS:
        print("Safidy tsy mety (1-4 ihany).")
        sys.exit(1)

    tier_code, label = PLANS[plan_choice]
    uses = 3 if uses_choice >= 3 else 1
    clean_id = normalize_id(device_id)
    if uses == 1 and not clean_id:
        print("Mila ID Mpanjifa ny kaody indray ampiasaina (1).")
        sys.exit(1)

    target_label = clean_id if clean_id else "Fitaovana 3 (Rehetra)"
    print(f"\nKarazana: {label} | Fampiasana: {uses} | ID: {target_label}")
    print("-" * 44)
    for _ in range(count):
        print(generate_key(tier_code, uses, clean_id))


if __name__ == "__main__":
    main()
