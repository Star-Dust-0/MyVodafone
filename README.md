<div align="center">

<img src="docs/icon.png" width="96" alt="My Vodafone icon">

# My Vodafone

**Your Vodafone Egypt account, in Arabic, on your own phone.**

![Platform](https://img.shields.io/badge/platform-Android%207.0%2B-green)
![Version](https://img.shields.io/badge/version-2.0.2-orange)
![License](https://img.shields.io/badge/license-MIT-blue)

[Download](https://github.com/Star-Dust-0/MyVodafone/releases/latest) · [Features](#features) · [Screenshots](#screenshots) · [Install](#download-and-install)

</div>

My Vodafone is an Arabic, right-to-left Android app that shows your own Vodafone Egypt account the way the website shows it: your plan, what is left of it, the days until it renews, and your balance. It is an unofficial, read-only client, not affiliated with Vodafone, and it never changes anything on your account. Anything that does (charging, changing a plan, paying, transferring) opens Vodafone's own site in your browser, where it belongs.

## Features

| Feature | What it does |
| --- | --- |
| **Your plan at a glance** | The allowance your line leads with, how much of it is left, and the days until renewal. |
| **Every allowance, separately** | Flexes, internet, minutes and messages each on their own card with the balance, for whatever kind of line you have. |
| **Opens where you left it** | The last reading is kept, so the app shows your figures immediately and says how old they are while it refreshes. |
| **Three real services** | Refresh, the nearest branch, and your account on Vodafone's site. Nothing that only pretends to work. |
| **What you spend each day** | A week of readings kept on the phone, drawn as bars under the plan, with the daily average you are actually running at. |
| **Reads itself every six hours** | A background read on Wi-Fi or mobile, so the figures are current when you open the app, with a warning before the allowance runs out and before it renews. |
| **A widget for your home screen** | The allowance, what is left and the days to renewal in a small or a medium widget, each showing the line you choose. |
| **Arabic, right to left** | Built for Arabic, follows your system text size, and has light and dark appearance. |
| **Nothing stored in the open** | Your password is never written anywhere; the session is encrypted with a key held by the phone, and signing out clears it. |

## Screenshots

<div align="center">

| Sign in | Home | Plan |
| --- | --- | --- |
| <img src="docs/screenshots/light-signin.png" width="240"> | <img src="docs/screenshots/light-home.png" width="240"> | <img src="docs/screenshots/light-plan.png" width="240"> |
| **A week of usage** | **Services** | **More** |
| <img src="docs/screenshots/light-chart.png" width="240"> | <img src="docs/screenshots/light-services.png" width="240"> | <img src="docs/screenshots/light-more.png" width="240"> |
| **Home (dark)** | **Plan (dark)** | **Sign in (dark)** |
| <img src="docs/screenshots/dark-home.png" width="240"> | <img src="docs/screenshots/dark-plan.png" width="240"> | <img src="docs/screenshots/dark-signin.png" width="240"> |

</div>

## Download and install

The current version is **2.0.2**. Get the signed APK from the [latest release](https://github.com/Star-Dust-0/MyVodafone/releases/latest):

1. Download `MyVodafone-2.0.2.apk`.
2. Open it on your phone.
3. Allow installing from that source when Android asks.

## Requirements

- Android 7.0 or newer.
- An internet connection.
- A Vodafone Egypt line. Your number and password go to Vodafone's own sign-in service and nowhere else.

## Project structure

```
MyVodafone/
├── app/
│   ├── build.gradle              app module, SDK levels and signing
│   ├── proguard-rules.pro        release shrinking rules
│   └── src/
│       ├── main/
│       │   ├── java/io/github/stardust/myvodafone/   app code
│       │   └── res/              layouts, drawables, fonts, mipmaps
│       ├── debug/  release/      build variants
│       └── test/                 unit tests
├── docs/
│   ├── icon.png                  app icon used by this README
│   └── screenshots/              the screenshots above
├── gradle/                       version catalog and wrapper
├── licenses/                     Noto Sans Arabic licence and notice
├── tools/                        SDK setup, smoke test, screen test
├── build.gradle                  root build file
└── settings.gradle               module list
```

## Branches and releases

`main` is the only branch, and every change lands on it. Releases are cut from `main` as signed APKs published on the [releases page](https://github.com/Star-Dust-0/MyVodafone/releases), and the notes for each one live in `RELEASE_NOTES.md`, not in this file.

## Privacy

- The app signs in the same way Vodafone's website does, and reads only the usage report and plan record that the site already shows you.
- Your password is never stored, never logged, and is gone from memory once the sign-in finishes.
- The session is kept encrypted with a key that lives in the phone's keystore. Signing out deletes the session and the saved reading.
- If Vodafone's site blocks the app's own requests, the app can sign you in through Vodafone's page inside the app instead, restricted to `https://web.vodafone.com.eg`.

## License

MIT. See [LICENSE](LICENSE).

<div align="center">

*My Vodafone is an unofficial client. Vodafone's name and marks belong to Vodafone.*

**brought to you by [Instinct](https://instinct.com)**

</div>
