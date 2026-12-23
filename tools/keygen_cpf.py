#!/usr/bin/env python3
"""
CashPointF Cloud — Mpamorona Lakile Lisansa (Offline Keygen / Termux)
Ampiasaina:
  python3 tools/keygen_cpf.py CPF-9RSN-CS7N 1M
  python3 tools/keygen_cpf.py CPF-9RSN-CS7N 3M
  python3 tools/keygen_cpf.py CPF-9RSN-CS7N 1Y
  python3 tools/keygen_cpf.py CPF-9RSN-CS7N LT
"""
import datetime
import hashlib
import hmac
import re
import sys

SECRET = b"CPF-CLOUD-V1-LICENSE-SIG-2026"
PLANS = {
    "1M": ("1 Volana (30 andro)", 30),
    "3M": ("3 Volana (90 andro)", 90),
    "1Y": ("1 Taona (365 andro)", 365),
    "LT": ("Mandrakizay", None),
}


def normalize_id(raw: str) -> str:
    return re.sub(r"[^A-Z0-9\-]", "", raw.strip().upper())


def generate_key(account_id: str, plan_code: str, now_utc: datetime.datetime | None = None) -> tuple[str, str, str]:
    norm_id = normalize_id(account_id)
    if len(norm_id) < 4:
        raise ValueError("Diso ny ID Kaonty.")
    plan_code = plan_code.strip().upper()
    if plan_code not in PLANS:
        raise ValueError(f"Karazana diso: {plan_code}. Ampiasao: 1M, 3M, 1Y, na LT.")

    label, days = PLANS[plan_code]
    if days is None:
        expiry_token = "PERM"
        expiry_human = "Mandrakizay (tsy misy fahataperana)"
    else:
        base = now_utc or datetime.datetime.now(datetime.timezone.utc)
        exp = base + datetime.timedelta(days=days)
        expiry_token = exp.strftime("%Y%m%d")
        expiry_human = exp.strftime("%d/%m/%Y 23:59 UTC")

    payload = f"{norm_id}|{plan_code}|{expiry_token}".encode("utf-8")
    sig = hmac.new(SECRET, payload, hashlib.sha256).hexdigest()[:12].upper()
    key = f"CPF1-{plan_code}-{expiry_token}-{sig}"
    link = f"cashpointf://activate?key={key}"
    return key, link, f"{label} · Tapitra: {expiry_human}"


def main() -> None:
    if len(sys.argv) < 3:
        print("Ampiasaina: python3 tools/keygen_cpf.py <ID_KAONTY> <1M|3M|1Y|LT>")
        print("Ohatra:     python3 tools/keygen_cpf.py CPF-9RSN-CS7N 1M")
        sys.exit(1)

    account_id = sys.argv[1]
    plan_code = sys.argv[2]
    key, link, info = generate_key(account_id, plan_code)
    print("\n=== CashPointF Cloud License Key ===")
    print(f"ID Kaonty : {normalize_id(account_id)}")
    print(f"Lisansa   : {info}")
    print(f"Lakile    : {key}")
    print(f"Rohy App  : {link}")
    print("\n--- Hafatra alefa WhatsApp ---")
    print("Salama tompoko, indro ny lakile lisansa CashPointF Cloud-nao:")
    print(f"• ID: {normalize_id(account_id)}")
    print(f"• {info}")
    print(f"• Lakile: {key}")
    print(f"• Rohy (tsindrio mivantana): {link}")


if __name__ == "__main__":
    main()
