# Play upload key and PEPK

Nick runs this on his own CachyOS machine, in Fish. This repository never creates, stores, or uploads a signing key. Do not paste a keystore, password, or PEPK zip into chat, a commit, or a CI log.

The GitHub release key and the Play app-signing key should be the same RSA-4096 key if Play installs and Obtainium installs must update each other. Play still needs a separate upload key for the AAB. Decide this before the first open or production rollout.

## 1. Create the keys offline

Run these yourself. Use a password manager. The certificate name is only `CN=LabDeck`.

```fish
keytool -genkeypair -keystore labdeck-release.p12 -storetype PKCS12 -alias labdeck -keyalg RSA -keysize 4096 -validity 11000 -dname "CN=LabDeck"
keytool -genkeypair -keystore labdeck-upload.p12 -storetype PKCS12 -alias upload -keyalg RSA -keysize 4096 -validity 11000 -dname "CN=LabDeck Upload"
```

Keep two encrypted offline copies of `labdeck-release.p12`. Losing it means users must uninstall before they can install a build signed with a new key.

## 2. Put the GitHub release secrets in the `release` environment

In the repository settings, create an environment named `release` with yourself as the required reviewer. Add these environment secrets. Do not add them as repository secrets that a pull request can read.

- `KEYSTORE_BASE64`: `base64 -w 0 labdeck-release.p12`
- `KEYSTORE_PASSWORD`
- `KEY_ALIAS`: `labdeck`
- `KEY_PASSWORD`: the same password as the store for a PKCS12 file

The release workflow builds without secrets, then signs only after the environment is approved. Nobody should tag a release until those secrets exist.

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
3. Upload the first build to internal testing.
4. A new personal account needs a closed test with at least 12 testers opted in for 14 days before production.
5. Reviewers have no homelab. Turn on Settings, Sample data for review, before recording the review video.

This project does not publish to Play, tag a release, or upload an APK.
