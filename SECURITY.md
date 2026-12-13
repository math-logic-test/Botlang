# Security Policy

## Supported Versions

| Version | Supported |
| ------- | --------- |
| 0.1.x   | Yes       |

## Reporting a Vulnerability

If you discover a security vulnerability, credential exposure, or signing issue in **Botlang**, please **do not** open a public issue with exploit details.

Instead:
1. Use GitHub's **Private Vulnerability Reporting** (if enabled under the repository's **Security** tab), or
2. Contact the maintainer (**Tamal Mitra** / `@math-logic-test`) privately so the issue can be patched before public disclosure.

## Credential & Keystore Hygiene

- Never commit `.env`, API keys, Personal Access Tokens, or `.jks`/`.keystore` files to any branch.
- Always store release signing credentials exclusively in GitHub Actions Secrets (`RELEASE_KEYSTORE_BASE64`, `STORE_PASSWORD`, `KEY_PASSWORD`).
- Rotate any token immediately if it is accidentally exposed in logs or commits.
