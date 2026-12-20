# Release notes

## 1.0.4

Three defects from his own phone, each traced to its cause.

- **The package bar on the home card draws again.** It was resized by a layout listener, which left
  it at zero width while the figures beside it were right; it is now one view that paints its own
  fraction, with explicit bounds on both screens.
- **The package lifetime counts again.** "0 يوم على التجديد" was not a counting error: the renewal
  date never parsed, because one pattern only fitted the offset shape his line does not send. Every
  shape the operator's services use is now read - offset with or without a colon, a Z suffix, a
  bare date, a local time, a /Date(…)/ stamp - and a missing date says so instead of showing zero.
- **"إدارة الباقة على موقع ڤودافون" opens the page.** Its handler only switched to the tab it was
  already on. It opens the site's own page inside the app, as the recharge, account and store
  entries now do.
- **Internet and call sub-bundles read as consumption**: what he has used out of what the plan
  gives, marked المستهلك, instead of a "0 من 111" that looked like nothing was left. A sub-bundle
  with nothing to say is not drawn at all.
- **The sign-in mark is Vodafone's own asset**, taken path for path from the sprite their site
  serves, instead of a hand-drawn approximation.

## 1.0.3

A services tab and a recharge screen, both built from what the account really reports.

- **New services tab.** Every service the line carries, split the way the site splits it: flexes,
  internet, minutes and any other unit, each with every allowance the reading carried and what is
  left of it. The list comes from the live report, so a product the line has not got can never
  appear as an empty card.
- **Products the line does not carry** are named in their own section, with the site's own answer,
  instead of being hidden or guessed at.
- **Recharge and balance transfer open inside the app.** The operator's own recharge page and
  balance-transfer page now open in the app, under the app's own bar with its back control and its
  light and dark theme: no browser chrome, no address bar, no jump out to a browser. The pages do
  the whole job themselves, including any one-time code the site asks for, so nothing about the
  amount, the fee or the confirmation is invented by this app. The transfer entry says what the
  site itself says: up to 50 EGP per transfer, 2% with a 0.20 EGP minimum.
- **Session sharing.** The cookies the app's own sign-in already holds are handed to the in-app
  page, so it starts from the same session where the site allows it; where the site still asks, its
  own sign-in appears inside the app rather than throwing the person out to a browser.
- **Balance figures read in ink**, not the alert colour: a prepaid balance is a figure, not a
  warning.
- Every screenshot in the README is regenerated from the build that produced this version.
