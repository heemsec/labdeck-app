# Play upload key and PEPK

Nick runs this on his own CachyOS machine, in Fish. This repository never creates, stores, or uploads a signing key. Do not paste a keystore, password, or PEPK zip into chat, a commit, or a CI log.

Recommended setup: Play uses the same app-signing key as GitHub releases, imported with PEPK, and a separate upload key for the AAB. Then a Play install and an Obtainium install can update each other. Decide this before the first open or production rollout.

## 1. Create the keys offline

Run these yourself. Use a password manager. The certificate names are `CN=HomeLab Deck` and `CN=HomeLab Deck Upload`.

```fish
keytool -genkeypair -keystore labdeck-release.p12 -storetype PKCS12 -alias labdeck -keyalg RSA -keysize 4096 -validity 11000 -dname "CN=HomeLab Deck"
keytool -genkeypair -keystore labdeck-upload.p12 -storetype PKCS12 -alias upload -keyalg RSA -keysize 4096 -validity 11000 -dname "CN=HomeLab Deck Upload"
```

Keep two encrypted offline copies of `labdeck-release.p12`. Losing it means users must uninstall before they can install a build signed with a new key.

## 2. Put the GitHub release secrets in two environments

In the repository settings, create an environment named `release` with yourself as the required reviewer. Limit deployments to tags matching `v*`. Add these environment secrets. Do not add them as repository secrets that a pull request can read. After the signing job creates a draft, publish that draft yourself. The workflow does not publish it.

- `KEYSTORE_BASE64`: `base64 -w 0 labdeck-release.p12`
- `KEYSTORE_PASSWORD`
- `KEY_ALIAS`: `labdeck`
- `KEY_PASSWORD`: the same password as the store for a PKCS12 file
- `UPLOAD_KEYSTORE_BASE64`: `base64 -w 0 labdeck-upload.p12`
- `UPLOAD_KEYSTORE_PASSWORD`
- `UPLOAD_KEY_ALIAS`: `upload`
- `UPLOAD_KEY_PASSWORD`: the same password as the upload store for a PKCS12 file

Optional environment variables on `release`:

- `EXPECTED_CERT_SHA256`: the APK signing-certificate SHA-256. When it is set, the signing job fails if the signed APK does not match.
- `EXPECTED_UPLOAD_CERT_SHA256`: the upload-certificate SHA-256. When it is set, the signing job fails if the signed Play bundle does not match.

Create a second environment named `release-build`. Limit it to tags matching `v*`. Do not add a required reviewer. Put only this secret there:

- `LABDECK_SENTRY_DSN`: the Sentry US ingest address for official tag builds

The unsigned build reads `LABDECK_SENTRY_DSN` from `release-build`. The signing keys stay in `release`. A tag therefore needs one approval, on the signing job. Do not put `LABDECK_SENTRY_DSN` in `release`, and do not add it as a repository secret. Pull request CI never reads it. The tag build fails if the secret is missing or is not a Sentry US ingest address. A local or pull-request build with no address still succeeds and cannot send crash reports. Crash reporting stays off until the person turns on Settings, Send crash reports.

Nobody should tag a release until those environment secrets exist.

## 2a. Play bundle

The signing job builds nothing. It signs the APK with the release key and the AAB with the upload key (`jarsigner`). apksigner 36 signs this minSdk 31 APK with signature scheme v3 even when v2 is requested. Verification accepts v2 or v3, requires exactly one signer that matches the release keystore, and rejects unsigned, tampered, wrong-key, and v1-only APKs. The Play bundle must have exactly one signer that matches the upload keystore, every entry must be signed, and that certificate must differ from the APK signer. The signed APK goes on the draft GitHub release. The signed AAB is a workflow artifact named `play-aab`, kept for 14 days. Unsigned APK and AAB artifacts are kept for 1 day. The Play bundle is not a GitHub release asset, so Obtainium cannot pick it up. Download that artifact and upload it to Play Console yourself. This project does not upload to Play. Decoded keystores are deleted even if signing fails.

## 3. Encrypt the app-signing key for Play

Download Google's PEPK tool from Play Console, Play app signing, when you choose to provide your own key. Then, still on your machine:

```fish
java -jar pepk.jar --keystore=labdeck-release.p12 --alias=labdeck --output=labdeck-pepk.zip --include-cert --rsa-aes-encryption --encryption-key-path=encryption_public_key.pem
```

Upload `labdeck-pepk.zip` in Play Console. Do not commit it. Register the upload certificate from:

```fish
keytool -exportcert -keystore labdeck-upload.p12 -alias upload -rfc
```

## 4. Play tracks

1. Create the app as HomeLab Deck. The installed application id stays `io.github.heemsec.homelabdeck`.
2. Complete App content, Data safety, and the store listing. Data safety can say the app collects nothing if crash reports stay off, or declare optional crash logs if a build includes a Sentry address.
3. Upload the signed `play-aab` workflow artifact to internal testing. Do not upload the GitHub release APK as the Play bundle.
4. A new personal account needs a closed test with at least 12 testers opted in for 14 days before production.
5. Reviewers have no homelab. Turn on Settings, Sample data for review, before recording the review video.

This project does not publish to Play, tag a release, or upload an APK.
