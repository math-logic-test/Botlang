# First-Time Keystore Setup Guide (Persistent Signing Key)

**Important:** Android requires **every update** of an app to be signed with the **exact same release certificate**. Never generate random keys per build—if you lose your release keystore or switch keys, users cannot update the app without uninstalling it first, and Google Play will reject the update.

This guide shows you how to create **one permanent release keystore** (`my-upload-key.jks`) and connect it securely to GitHub Actions.

---

## Step 1: Generate Your Permanent Keystore (One-Time Only)

On your computer (or any terminal with Java `keytool` installed), run:

```bash
keytool -genkeypair -v \
  -keystore my-upload-key.jks \
  -alias upload \
  -keyalg RSA \
  -keysize 2048 \
  -validity 10000
```

> **Note:** Keep `-alias upload` exact—`app/build.gradle.kts` is pre-configured with `keyAlias = "upload"`.

When prompted:
1. Enter a strong **keystore password** (remember this as `STORE_PASSWORD`).
2. Enter a strong **key password** (remember this as `KEY_PASSWORD` — you may use the same password or a separate one).
3. Fill in your details (e.g., Name: `Tamal Mitra`, Organization: `Botlang`, Country: `IN`).
4. Confirm with `yes`.

**Back up `my-upload-key.jks` and your passwords in a safe offline place (like a password manager or encrypted drive). Never commit `.jks` files to Git!**

---

## Step 2: Convert the Keystore to Base64

Convert `my-upload-key.jks` into a single-line Base64 string so it can be stored safely in GitHub Secrets:

- **Linux / Git Bash (Windows):**
  ```bash
  base64 -w 0 my-upload-key.jks > keystore.base64.txt
  ```
- **macOS:**
  ```bash
  base64 -i my-upload-key.jks -o keystore.base64.txt
  ```

Copy the entire contents of `keystore.base64.txt`, then delete `keystore.base64.txt` from your disk.

---

## Step 3: Add Secrets to GitHub

1. Open your repository on GitHub: **https://github.com/math-logic-test/Botlang**
2. Go to **Settings → Secrets and variables → Actions**.
3. Click **New repository secret** and create these **three** secrets:

| Secret Name | Value |
| --- | --- |
| `RELEASE_KEYSTORE_BASE64` | Full single-line Base64 text from Step 2 |
| `STORE_PASSWORD` | The keystore password you entered in Step 1 |
| `KEY_PASSWORD` | The key password you entered in Step 1 |

---

## Step 4: Verify Both Debug and Release APKs in GitHub Actions

- Every push to `main` runs **Android CI**, which builds:
  - **Debug APK** (signed with the consistent `debug.keystore` restored from `debug.keystore.base64`)
  - **Release APK** (signed with your persistent `my-upload-key.jks` from GitHub Secrets)
- Pushing a version tag (e.g., `git tag v0.1.0 && git push origin v0.1.0`) triggers the **Release APK** workflow and publishes both APKs + `SHA256SUMS.txt` on the GitHub **Releases** page.
