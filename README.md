<div align="center">

# My Vodafone

An Arabic, right-to-left Android client for your own Vodafone Egypt account.

</div>

**Unofficial.** This app is not affiliated with Vodafone. It signs in to Vodafone Egypt's own site with the number and password you type, and shows the figures that account already reports. It never recharges, transfers, subscribes or changes anything.

**What it does**

| Screen | What you get |
| --- | --- |
| Sign in | Your mobile number and password, entered on your own device |
| Home | Your plan, the allowance it leads with out of the total, days to renewal, your balance, and three real services: refresh, nearest branch, and your account on the site |
| Plan | Every allowance the account reports, each on its own card: flexes, internet, minutes, messages, plus the balance |
| More | Refreshing, opening your account on the site, the nearest branch, appearance, help and privacy, about, and signing out |

Anything that changes the account - charging, changing a plan, paying, transferring - opens the operator's own site in your browser, where it belongs. The app itself only reads.

The interface is Arabic right-to-left and follows your system's text size. Light and dark appearance can follow your device or be selected in the app.

**How it handles your password**

- The app signs in the same way the website does: it asks the identity service for a sign-in page, posts your number and password to that page, and exchanges the returned code for a token.
- Your password is never written to storage, never logged, and is not kept in memory after the sign-in finishes.
- Only the tokens are kept, encrypted with a key that lives in the Android keystore. Signing out deletes them.
- Every read is a plain GET of the usage report and the plan record. Nothing is written to your account.

**If the site's edge refuses the app**, a second route signs in through the site's own page inside the app: you type your number and password on Vodafone's page itself, and the app reads the dashboard data that page loads. The page is locked to `https://web.vodafone.com.eg`, file and content access are off, and mixed content is refused.

**What it keeps on your phone**

- The last reading, so the app opens with your figures instead of a spinner. Home says how old that reading is, and a refresh replaces it.
- The session tokens, encrypted as above. Signing out clears both the tokens and the cached reading.

**If something does not work**, the app says which part failed: the number shape, the number or password, the connection, or the site having changed. It never shows placeholder figures in place of your account.

## Build

```
./gradlew testDebugUnitTest lintDebug assembleDebug assembleRelease
```

Release builds are minified and shrunk, talk only to the live account, and carry no sample figures at all. Debug builds include a fixtures class in `app/src/debug` so the screens can be exercised on an emulator without signing in.

## License

Source code is MIT-licensed. Vodafone's name and marks belong to their respective owners and are not covered by this license. [Noto Sans Arabic](licenses/NotoSansArabic-OFL.txt) is distributed under the SIL Open Font License.
