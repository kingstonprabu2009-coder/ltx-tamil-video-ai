# Android client

Native Android client for the image-to-video API. The phone only selects/uploads the source image, submits a motion prompt, polls the job, and plays the returned MP4. LTX inference stays on the external GPU host.

## Build

The GitHub Actions workflow builds the debug APK. The app uses Android SDK 35, min SDK 26, and Java 17.

## Configure at runtime

Enter the deployed HTTPS Cloudflare Worker URL and API bearer token in the app. The token is not saved by this starter client. Do not hardcode tokens or GPU credentials into the APK.

## Current limitation

The GPU service deliberately returns `ltx_runtime_not_configured` until the real LTX runtime is integrated. The Android app is a client scaffold, not proof of working video generation. Tamil audio and lip-sync remain unverified quality gates.
