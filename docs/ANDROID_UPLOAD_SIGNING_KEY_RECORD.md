> **Gamma release note:** This is an owner-controlled signing-identity record inherited from the existing production workflow. It is not evidence that a Gamma AAB has been signed or that the certificate is registered for a Gamma release. Keep all private keystore bytes and passwords outside the repository; verify the public certificate fingerprint against Play Console before release.

> **Current status — 16 Dec 2026:** This record is operational guidance, not proof of possession or validity of the private upload keystore. Do not commit private keystores/passwords. The upload certificate must be compared with the certificate registered in Play Console by the owner. No signed AAB tied to current Alpha SHA has been evidenced. See [current repository audit](REPOSITORY_AUDIT_2026-12-16.md).

# Director X Android upload-signing key record

> **Current audit note — 16 December 2026:** The latest repository-wide documentation/source audit is recorded in [REPOSITORY_AUDIT_2026-12-16.md](REPOSITORY_AUDIT_2026-12-16.md). It supersedes the status/date/SHA snapshot in this document where they differ. Audited Alpha source: `71161c5cb45698595bf895e7152f29d02e129235`. The current full-verification run [49717397318](https://github.com/AssayFlux/Director-X/actions/runs/49717397318) is still in progress; only Firebase backend policy/type checks have completed successfully so far. Historical results below remain historical and must not be read as results for this SHA.


**Status:** Verified against the local Termux keystore listing and the repository-pinned public certificate fingerprint on 2026-12-14.

## Private upload keystore — owner-held, never commit

| Field | Verified value |
|---|---|
| Original file name | `directorx-upload.jks` |
| Local Termux path | `$HOME/directorx-upload.jks` |
| User's internal-storage copy | `Internal storage/Download/directorx-upload.jks` (owner reports copying it there; verify the copy exists before relying on it) |
| Keystore format/provider | `PKCS12` / `SUN` |
| Entry count | 1 |
| Alias | `directorx-upload` |
| Entry type | `PrivateKeyEntry` |
| Certificate chain length | 1 |
| Public-key algorithm/size | RSA / 2048-bit |
| Certificate signature algorithm | `SHA384withRSA` |
| Certificate serial | `1eb9015bd9a3d160` |
| Certificate validity | 2026-12-13 10:22:39 GMT through 2054-04-30 10:22:39 GMT |
| Subject / issuer | `CN=MD SAFARUJJAMAN, OU=ASSAYFLUX, O=ASSAYFLUX, L=KOLKATA, ST=WEST BENGAL, C=91` (self-signed; subject equals issuer) |

The file extension is `.jks`, but the keystore reports **PKCS12**, not the legacy JKS format. The production workflow decodes the uploaded secret to a temporary `.p12` path and Gradle loads it as PKCS12. Preserve the original file; do not convert it just to change its extension.

## Public certificate identity — repository copy

- Public certificate: [`app/Sign-In/certificate.pem`](../app/Sign-In/certificate.pem)
- Machine-readable pin: [`app/release-signing-identity.json`](../app/release-signing-identity.json)
- SHA-256 (colon-separated):

```text
7C:EB:E2:4A:67:7E:34:26:31:9E:9D:0B:62:77:B8:F2:69:1F:C9:97:D0:DA:BF:7C:CF:F0:6A:A3:9C:63:80:6A
```

- SHA-256 (hex, as stored in JSON):

```text
7cebe24a677e3426319e9d0b6277b8f2691fc997d0dabf7ccff06aa39c63806a
```

**Match result:** The SHA-256 reported by the user's `keytool -list -v` output matches the repository's pinned `certificateSha256` exactly, byte for byte. The subject and validity dates also match the repository certificate metadata. No fingerprint correction, new key, or upload-key reset is indicated by this comparison.

The SHA-1 fingerprint reported by the local keystore is:

```text
16:B7:06:B0:DB:4B:ED:1A:82:39:50:F0:47:FC:4E:AE:7D:EB:DD:BC
```

## GitHub Actions production signing configuration

The workflow is [`.github/workflows/production-aab.yml`](../.github/workflows/production-aab.yml). Configure its protected environment named `directorx-production-signing-v2` before dispatching it.

Set these Environment secrets in `directorx-production-signing-v2`. The workflow preflight rejects non-ASCII signing passwords and leading/trailing whitespace without printing either value. It then verifies the private key can be unlocked and that its certificate matches the pinned SHA-256.



| Secret | Required value |
|---|---|
| `DIRECTORX_KEYSTORE_BASE64` | Base64 encoding of the original `directorx-upload.jks` file (its contents are PKCS12) |
| `DIRECTORX_STORE_PASSWORD` | The keystore password, entered privately by the owner |
| `DIRECTORX_KEY_ALIAS` | `directorx-upload` |
| `DIRECTORX_KEY_PASSWORD` | The private-key password, entered privately by the owner |
| `DIRECTORX_FIREBASE_APP_ID` | Production Firebase Android app ID |
| `DIRECTORX_FIREBASE_API_KEY` | Production Firebase API key |
| `DIRECTORX_FIREBASE_PROJECT_ID` | Production Firebase project ID |

To generate the base64 value locally in Termux without printing the keystore or password:

```bash
base64 -w 0 "$HOME/directorx-upload.jks"
```

Copy the resulting single-line output directly into the GitHub Environment secret `DIRECTORX_KEYSTORE_BASE64`. Do not paste it into a repository file, issue, commit, or chat. If the Termux version of base64 does not support `-w 0`, use:

```bash
base64 "$HOME/directorx-upload.jks" | tr -d '\\n'
```

Use the exact alias `directorx-upload`. Do not guess or disclose either password. Never commit the private keystore, base64 output, passwords, or private key material.

## Owner recovery and backup checklist

- [ ] Keep the original `$HOME/directorx-upload.jks` unchanged.
- [ ] Keep the internal-storage copy and verify it by comparing SHA-256 file hashes with the original.
- [ ] Keep at least one additional encrypted backup in a separate secure location.
- [ ] Store the keystore password and key password in a reputable password manager, separately from the keystore file.
- [ ] Do not rely on the public `.pem` certificate as a backup of the private key; it cannot sign bundles.
- [ ] Before a production build, confirm the Play Console's registered **upload certificate** has this SHA-256 fingerprint. Do not confuse it with Google's separate Play App Signing certificate.
- [ ] Run the production AAB workflow and confirm its AAB signer check passes before uploading the bundle.

## Evidence boundary

This record documents the exact `keytool -list -v` output supplied by the owner on 2026-12-14 and the existing repository identity configuration. It does not claim that the keystore has been tested by signing a new AAB, that the internal-storage copy has been independently inspected, or that the Play Console upload-certificate screen has been freshly checked. Those checks remain outstanding until performed.
