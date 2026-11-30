#!/usr/bin/env python3
"""Regenerate LabDeck TLS test fixtures. TEST-ONLY keys; placeholder hosts only.
Running this again creates NEW keys, so fingerprints.json changes too. Commit outputs together."""
import datetime as dt, hashlib, ipaddress, json
from cryptography import x509
from cryptography.x509.oid import NameOID, ExtendedKeyUsageOID
from cryptography.hazmat.primitives import hashes, serialization
from cryptography.hazmat.primitives.asymmetric import ec

UTC = dt.timezone.utc
VALID = (dt.datetime(2026, 1, 1, tzinfo=UTC), dt.datetime(2046, 1, 1, tzinfo=UTC))
EXPIRED = (dt.datetime(2020, 1, 1, tzinfo=UTC), dt.datetime(2021, 1, 1, tzinfo=UTC))
HOST, IP = "svc.example.lab", "192.168.1.10"

def key(): return ec.generate_private_key(ec.SECP256R1())
def name(cn): return x509.Name([x509.NameAttribute(NameOID.COMMON_NAME, cn), x509.NameAttribute(NameOID.ORGANIZATION_NAME, "LabDeck Test Fixtures")])

def cert(subject_cn, subject_key, issuer_cn, issuer_key, validity=VALID, ca=False, path_len=None, sans=(HOST,), ips=(IP,)):
    b = (x509.CertificateBuilder().subject_name(name(subject_cn)).issuer_name(name(issuer_cn))
         .public_key(subject_key.public_key()).serial_number(x509.random_serial_number())
         .not_valid_before(validity[0]).not_valid_after(validity[1])
         .add_extension(x509.BasicConstraints(ca=ca, path_length=path_len), critical=True)
         .add_extension(x509.SubjectKeyIdentifier.from_public_key(subject_key.public_key()), critical=False))
    if ca:
        b = b.add_extension(x509.KeyUsage(digital_signature=True, key_cert_sign=True, crl_sign=True, content_commitment=False,
            key_encipherment=False, data_encipherment=False, key_agreement=False, encipher_only=False, decipher_only=False), critical=True)
    else:
        alt = [x509.DNSName(s) for s in sans] + [x509.IPAddress(ipaddress.ip_address(i)) for i in ips]
        if alt: b = b.add_extension(x509.SubjectAlternativeName(alt), critical=False)
        b = b.add_extension(x509.ExtendedKeyUsage([ExtendedKeyUsageOID.SERVER_AUTH]), critical=False)
    return b.sign(issuer_key, hashes.SHA256())

out, meta = {}, {}
def save(fname, c, k=None, note=""):
    open(fname + ".crt.pem", "wb").write(c.public_bytes(serialization.Encoding.PEM))
    open(fname + ".crt.der", "wb").write(c.public_bytes(serialization.Encoding.DER))
    if k is not None:
        open(fname + ".key.pem", "wb").write(k.private_bytes(serialization.Encoding.PEM, serialization.PrivateFormat.PKCS8, serialization.NoEncryption()))
    spki = c.public_key().public_bytes(serialization.Encoding.DER, serialization.PublicFormat.SubjectPublicKeyInfo)
    meta[fname] = {"note": note, "subject": c.subject.rfc4514_string(), "issuer": c.issuer.rfc4514_string(),
        "notBefore": c.not_valid_before_utc.isoformat(), "notAfter": c.not_valid_after_utc.isoformat(),
        "sha256_cert": hashlib.sha256(c.public_bytes(serialization.Encoding.DER)).hexdigest().upper(),
        "sha256_spki": hashlib.sha256(spki).hexdigest().upper(), "has_private_key": k is not None}

# 1. self-signed leaves
ka = key(); save("selfsigned_a", cert(HOST, ka, HOST, ka), ka, "Self-signed leaf A. The baseline TOFU pin.")
save("selfsigned_a_renewed_samekey", cert(HOST, ka, HOST, ka), ka, "A renewed with the SAME key: sha256_cert differs, sha256_spki equals A")
kb = key(); save("selfsigned_b_rekeyed", cert(HOST, kb, HOST, kb), kb, "A renewed with a NEW key: both hashes differ (true mismatch)")
save("selfsigned_a_expired", cert(HOST, ka, HOST, ka, EXPIRED), ka, "Same key as A, expired 2021")
kw = key(); save("selfsigned_wronghost", cert("other.example.lab", kw, "other.example.lab", kw, sans=("other.example.lab",), ips=("192.168.1.99",)), kw, "SAN does not match svc.example.lab / 192.168.1.10")
kn = key(); save("selfsigned_nosan_ip", cert(IP, kn, IP, kn, sans=(), ips=()), kn, "No SAN at all (common for appliances): leaf pin must still accept on pinned host")

# 2. local CA, two-tier (mkcert-style)
kr = key(); root = cert("LabDeck Test Root CA", kr, "LabDeck Test Root CA", kr, ca=True, path_len=1)
save("localca_root", root, None, "Two-tier/three-tier root. Import this as the trust anchor")
kl = key(); save("localca_leaf_direct", cert(HOST, kl, "LabDeck Test Root CA", kr), kl, "Issued directly by localca_root")
# 3. three-tier (step-ca-style)
ki = key(); inter = cert("LabDeck Test Intermediate CA", ki, "LabDeck Test Root CA", kr, ca=True, path_len=0)
save("localca_intermediate", inter, None, "Intermediate signed by localca_root")
kl2 = key(); save("localca_leaf_via_intermediate", cert(HOST, kl2, "LabDeck Test Intermediate CA", ki), kl2, "Issued by intermediate; WebView only shows this leaf")
kl3 = key(); save("localca_leaf_expired", cert(HOST, kl3, "LabDeck Test Root CA", kr, EXPIRED), kl3, "Issued by root, expired")
kl4 = key(); save("localca_leaf_wronghost", cert("other.example.lab", kl4, "LabDeck Test Root CA", kr, sans=("other.example.lab",), ips=()), kl4, "Valid chain, wrong host")
# 4. attacker CA with identical names
ke = key(); evil = cert("LabDeck Test Root CA", ke, "LabDeck Test Root CA", ke, ca=True, path_len=1)
save("evilca_root", evil, None, "Same subject DN as localca_root, different key. Must NOT be accepted")
kel = key(); save("evilca_leaf", cert(HOST, kel, "LabDeck Test Root CA", ke), kel, "Leaf for svc.example.lab from evilca_root (issuer name collides)")

# chain bundles for MockWebServer
open("chain_via_intermediate.pem", "wb").write(open("localca_leaf_via_intermediate.crt.pem", "rb").read() + open("localca_intermediate.crt.pem", "rb").read())
open("ca_bundle_root_plus_intermediate.pem", "wb").write(open("localca_root.crt.pem", "rb").read() + open("localca_intermediate.crt.pem", "rb").read())
json.dump({"host": HOST, "ip": IP, "generated_utc": dt.datetime.now(UTC).isoformat(timespec="seconds"), "certs": meta}, open("fingerprints.json", "w"), indent=2)
print("ok", len(meta))
