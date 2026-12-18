<div align="center">

# My Vodafone

An Arabic, right-to-left Android client for your own Vodafone Egypt account.

</div>

**Unofficial.** This app is not affiliated with Vodafone. It signs in to Vodafone Egypt's own site with the number and password you type, and shows the figures that account already reports. It never recharges, transfers, subscribes or changes anything.

**What it does**

| Screen | What you get |
| --- | --- |
| Sign in | Your mobile number and password, entered on your own device |
| Home | Your plan, the remaining allowance out of the total, days to renewal, and your balance |
| Plan | The same allowance broken into its own card and rows |
| Reports | A local demonstration of the eight-digit gate; detailed reports are not available |
| More | Services and payment entries, plus light and dark appearance |

The interface is Arabic right-to-left and follows your system's text size. Light and dark appearance can follow your device or be selected in the app.

**How it handles your password**

- The app signs in the same way the website does: it asks the identity service for a sign-in page, posts your number and password to that page, and exchanges the returned code for a token.
- Your password is never written to storage, never logged, and is not kept in memory after the sign-in finishes.
- Only a refresh token is kept, encrypted with a key that lives in the Android keystore. Signing out deletes it.
- Every read is a plain GET of the usage report and the plan record. Nothing is written to your account.

**If something does not work**, the app says which part failed: the number shape, the number or password, the connection, or the site having changed. It never shows placeholder figures in place of your account.

## Build

```
./gradlew assembleRelease
```

Release builds talk only to the live account. Debug builds can be built with a compile-time flag that fills the screens with sample figures so the interface can be exercised without signing in.

## License

Source code is MIT-licensed. Vodafone's name and marks belong to their respective owners and are not covered by this license. [Noto Sans Arabic](licenses/NotoSansArabic-OFL.txt) is distributed under the SIL Open Font License.
