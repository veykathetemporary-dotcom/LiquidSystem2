# Persistent APK signing and updates

Liquid System keeps the same Android application ID (`com.liquidsystem`) and must use one long-lived signing certificate for every installable update. Never generate a new release key for a later build.

## One-time CI secrets

Create one Android release keystore and keep a secure offline backup. Do not commit the keystore or its passwords to this repository.

Add these repository Actions secrets under **Settings → Secrets and variables → Actions**:

- `LIQUID_KEYSTORE_BASE64`: base64-encoded contents of the keystore file.
- `LIQUID_KEYSTORE_PASSWORD`: keystore password.
- `LIQUID_KEY_ALIAS`: key alias.
- `LIQUID_KEY_PASSWORD`: key password.

After all four secrets exist, each workflow run creates a signed `LiquidSystem-update-apk` artifact and a matching prerelease. The workflow run number is used as the monotonically increasing Android versionCode.

## Android-only key generation (Termux)

In Termux, install OpenJDK, then create the keystore once:

```sh
pkg update
pkg install openjdk-17
keytool -genkeypair -v -keystore liquid-system-release.jks -alias liquid-system -keyalg RSA -keysize 4096 -validity 10000
base64 -w 0 liquid-system-release.jks > liquid-system-release.b64
```

Copy the one-line contents of `liquid-system-release.b64` into `LIQUID_KEYSTORE_BASE64`. Save the two passwords and alias in their matching secrets. Keep `liquid-system-release.jks` and a backup private; losing the key means future APKs cannot update existing installs.

## Future companion modules

Every separately installable Liquid System companion APK must:
1. Use a unique, permanent applicationId of its own.
2. Use the same release signing keystore and the same four CI secrets.
3. Increase its own versionCode on every published update.
4. Never change its applicationId or signing certificate after first public installation.

A module APK can only update its own package; signing does not merge separate APKs into one package. The app and companion modules can nevertheless share the same trusted signing identity.

## Migration note

The existing CI debug APKs were signed with ephemeral GitHub-runner debug keys. Android cannot update an app signed with a different certificate. Therefore, moving from those old debug builds to the first persistent-key release may require one final uninstall/reinstall. After that migration, all future builds signed with this same keystore install as ordinary updates and preserve app data.