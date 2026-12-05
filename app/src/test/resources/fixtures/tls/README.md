# TLS fixtures (Phase 3: pinning, local CA, WebView SSL)

**Test only.** The `*.key.pem` files in this folder are throwaway keys generated for unit tests. They must never be used for a real host, service, or deployment. They were generated on 2026-11-30, protect nothing, and use placeholder hosts (`svc.example.lab`, `192.168.1.10`).

Gitleaks skips `app/src/test/resources/fixtures/tls/*.key.pem` through the path allowlist in the repository `.gitleaks.toml`. That allowlist does not cover any other path.

- EC P-256 keys and SHA-256 signatures. Valid certs run 2026-01-01 to 2046-01-01, so tests won't rot. The `*_expired` certs ran 2020-01-01 to 2021-01-01.
- Every cert has `.crt.pem`, `.crt.der`, and a `.key.pem` (PKCS#8) where a server needs one.
- `fingerprints.json` holds subject, issuer, validity, and the uppercase hex of `sha256_cert` (SHA-256 of the cert DER, the leaf pin) and `sha256_spki` (SHA-256 of SubjectPublicKeyInfo, used for same-key renewal detection) for every cert. **Tests should read the expected hashes from this file, not hardcode them.**
- `chain_via_intermediate.pem` is leaf plus intermediate, for a MockWebServer that sends a full chain.
- `ca_bundle_root_plus_intermediate.pem` is the bundle the user imports in the "local CA" flow.
- `generate.py` regenerates everything. Running it creates NEW keys, so commit all outputs together.

Checked with `openssl verify`:
- `localca_leaf_direct` passes against `localca_root`.
- `localca_leaf_via_intermediate` passes with the intermediate and fails without it.
- `evilca_leaf`, `localca_leaf_expired`, and `localca_leaf_wronghost` (hostname check) all fail.
- `selfsigned_a_renewed_samekey` has the same SPKI as `selfsigned_a` and a different cert hash.

Serving one from MockWebServer (okhttp-tls):

```kotlin
val pem = res("tls/selfsigned_a.crt.pem") + res("tls/selfsigned_a.key.pem")
val held = HeldCertificate.decode(pem)
val serverCerts = HandshakeCertificates.Builder().heldCertificate(held).build()
server.useHttps(serverCerts.sslSocketFactory())
// For a chain: HeldCertificate for the leaf + .heldCertificate(held, intermediateX509)
```

| File | Purpose | sha256_cert (prefix) | key |
|---|---|---|---|
| `selfsigned_a` | Self-signed leaf A. The baseline TOFU pin. | `80E96327B0203C3E…` | yes |
| `selfsigned_a_renewed_samekey` | A renewed with the SAME key: sha256_cert differs, sha256_spki equals A | `CDF4074A506A511E…` | yes |
| `selfsigned_b_rekeyed` | A renewed with a NEW key: both hashes differ (true mismatch) | `06F1CD5B62E9CA37…` | yes |
| `selfsigned_a_expired` | Same key as A, expired 2021 | `3BDCD81EC2F374AC…` | yes |
| `selfsigned_wronghost` | SAN does not match svc.example.lab / 192.168.1.10 | `28B707BB3CCF072D…` | yes |
| `selfsigned_nosan_ip` | No SAN at all (common for appliances): leaf pin must still accept on pinned host | `08A1FF50060E6E9A…` | yes |
| `localca_root` | Two-tier/three-tier root. Import this as the trust anchor | `0B2861AA496D59F1…` | no |
| `localca_leaf_direct` | Issued directly by localca_root | `98FD56E0654B3E95…` | yes |
| `localca_intermediate` | Intermediate signed by localca_root | `4DA2D8F3D0F5FAC7…` | no |
| `localca_leaf_via_intermediate` | Issued by intermediate; WebView only shows this leaf | `E598D4379B15001A…` | yes |
| `localca_leaf_expired` | Issued by root, expired | `A87DF455BD2C7B9B…` | yes |
| `localca_leaf_wronghost` | Valid chain, wrong host | `2BC658073D06D85A…` | yes |
| `evilca_root` | Same subject DN as localca_root, different key. Must NOT be accepted | `FC0323E18F5BE98C…` | no |
| `evilca_leaf` | Leaf for svc.example.lab from evilca_root (issuer name collides) | `94718EFF83A74122…` | yes |
