# FreeAIGateway integration

This directory is tracked as a Git submodule, not copied source files.

- Upstream: https://github.com/Hansade2005/FreeAIGateway
- Pinned upstream commit: 1842d2fd223c1c4f8bb285b47443371e8aa654c3
- License: MIT (retain the upstream LICENSE file and notices)
- Upstream project is a self-hosted Node.js gateway; it is not an Android APK.
- Most provider integrations require API keys. Copying this code does not transfer paid subscriptions or provider accounts.
- The upstream README warns that the project is intended for personal experimentation and is not production-ready. Do not expose the backend publicly without authentication, HTTPS, rate limits, and deployment hardening.

Clone including the submodule:

```bash
git clone --recurse-submodules https://github.com/azd103307-bot/SHADOW-Xx.git
```

If the repository is already cloned:

```bash
git submodule update --init --recursive
```

The Android client and secure backend deployment are separate work and have not been built by this import.
