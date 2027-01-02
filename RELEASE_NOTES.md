# Release notes

## 2.2.0

The app now knows when its session is over, and stops pretending yesterday's figures are today's.

- **An expired session says so, and takes you back to the sign-in screen.** A token that has aged
  out with nothing to renew it, a refresh the identity service refuses, and a read refused as
  unauthenticated were all reported as "الرقم أو كلمة المرور مش صح", which blames the person for
  something they never typed. They are now their own answer, "انتهت جلستك مع ڤودافون. سجّل دخولك
  تاني لتحديث البيانات", and only the line whose session ended is signed out: its dead token and its
  reading go, the number stays saved, and every other line keeps its session. The sign-in screen
  opens with that number already filled in and the cursor in the password field. A refusal from the
  operator's edge (403 and its 555 wall) is still BLOCKED, because a wall is something to route
  around, not a session to drop.
- **A read that fails for an ordinary reason keeps the figures and says so.** Offline, the operator's
  server, a blocked edge: the last reading stays on screen under a small warning card with "جرّب
  تاني", "المتصفح" when the browser route is the way through, and a way to put it away. Before this,
  a failed refresh behind a cached dashboard said nothing at all and left the person reading stale
  numbers until they signed out by hand.
- **Opening the app the next day checks the session.** Coming back from the recent list does not run
  the launch code, so a resumed app now reads again when its figures are more than five minutes old or
  its token has already expired, and either brings fresh figures or moves cleanly to the sign-in
  screen. The "تحديث تلقائي" switch is respected, and pull-to-refresh and the refresh button still
  work with it off.
- **The background read no longer mixes the lines up.** It read every saved line at once through one
  repository that hands a second ask the first one's answer, so every line after the first was given
  line one's reading and line one's tokens were written over the other lines' entries. Each line is
  read on its own now, with its own client and cookie jar, one after another, and only its own
  reading is saved under its own key. A line whose session has ended leaves the store instead of
  being retried forever, and only a run where every line failed for a reason that may pass is retried.
- **Each line keeps its own reading, so switching is instant.** The cache held one reading under one
  key, so the second line replaced the first and every switch began from a shimmer. A reading belongs
  to the line it was read from now, and the reading the previous version left behind is still read
  once, so the upgrade costs nothing.
- **"تحديث تلقائي" actually means something.** Turning it off cancels the six-hourly work and stops
  it being scheduled at launch; turning it on puts it back. The widget's own refresh control still
  reads, because that is a person asking.
- **Widgets do not outlive the session they draw.** Signing out, removing a line, or losing a session
  now clears that line's widget figures and redraws the widgets, and a widget with nothing to show
  says "سجّل دخولك من التطبيق لعرض باقتك" instead of freezing on figures that are no longer true.
- **Smaller things that were in the way.** Deleting a line or a saved number asks first; "آخر تحديث"
  keeps counting while the app stays open instead of freezing at the age it had when it was drawn;
  the diagnostics row in المزيد opens and closes the diagnostics card and copies them whole, instead
  of opening the About sheet; leftover installers in the cache are deleted at launch; and a new
  release is noticed once a day as a dot on the menu and on المزيد, with no dialog nobody asked for.

## 2.1.0

The numbers the app remembers, and a way to update it without leaving the app.

- **The numbers you sign in with are on the sign-in screen.** A card under the title lists every line
  the app has been signed in to, newest first, with its name and what kind of line it is: موبايل،
  شريحة داتا، خط فاتورة. Tapping a number whose session is still open goes straight to its figures;
  tapping one whose session is gone fills the number and the name and puts the cursor in the password
  field, so a returning sign-in is one field. The list is a plain index with no password and no
  token in it: signing out still forgets the session, and never the number.
- **إدارة renames and removes.** A sheet behind إدارة renames a saved line, and removing a number
  drops it from the list along with its session when one is open. A name typed once is kept: signing
  in again from the form does not overwrite it.
- **The app updates itself from its own releases.** تحديث التطبيق asks GitHub for the latest release,
  shows its notes and the APK size, downloads the signed APK into the app's cache with a live bar,
  and hands it to Android's installer. The download is written to a `.part` file and only renamed
  when it is whole, and an APK is only ever taken from this repository's own release downloads.
- **About, and updates, reachable from everywhere.** The sign-in screen has the same ⋮ menu as the
  rest of the app - عن التطبيق and تحديث التطبيق - and المزيد has its own update row. About is a
  sheet now, with the version, the privacy page and the repository, and its one button checks for a
  new build.
- **The updater talks to GitHub and nothing else.** Its client is separate from the operator's: no
  cookie, no session, and two addresses - this repository's release API and its own download path.

## 2.0.2

Three defects a data SIM showed on a real line, and the diagnostics that make the next one answerable.

- **The badge names the plan, never a code.** A data SIM's plan record arrives empty or without a
  name, so the reading fell through to the rate plan code in the token and the header said "1101"
  beside the number. Every field the record can carry a name in is read, then the names inside the
  usage report itself, and a value that is only digits is never shown as a name; when nothing names
  the plan the line's own kind does: خط داتا، باقة فليكس، نظام فاتورة، كارت شحن. The plan record is
  also asked for with the session's token and, when the English record is empty, on its Arabic path.
- **The renewal date shows on a data SIM.** The date was only ever read from one place inside one
  object, and a data SIM's report puts it on the bucket, the balance or the entry instead, which left
  the renewal row blank. Every place the report can carry it is read now, and the day-first and
  month-name shapes that report writes (`15-01-2027`, `15-Jan-2027`) parse, with a fraction of a
  second of any length.
- **One allowance is written in one unit.** The unit was matched only against "GB", "MB" and "KB", so
  a payload that says "MegaBytes" was counted as an unknown unit, kilobytes never became gigabytes,
  and a used figure counted in another unit than the balance beside it was added to it as it stood.
  The unit is read case-insensitively from every spelling the site uses, a data kind with no unit is
  megabytes, a counter is converted into its balance's unit before the total is computed, and a
  gigabyte figure keeps its one decimal inside the ring as it does under it: 21.0, as the operator's
  own site writes it.
- **The diagnostics carry the shape of both payloads, redacted.** The last usage report and plan
  record are summarised in the diagnostics as their type codes, key names, units, where the validity
  object sits, and rounded figures, with the line's number, the MSISDN and any token taken out, and
  the dialog is selectable so the summary can be copied whole.


The sign-in, the sign-in through the operator's own page, and what the screens say when a read fails.

- **A password with a symbol signs in.** The form the app posts was percent-encoded twice, so a typed
  `@` reached the identity service as `%40` and the same password that was typed came back as a wrong
  one; the redirect address was doubled the same way. Each value goes out exactly once now, and the
  login and token bodies are asserted as a round trip in the unit tests.
- **A redirect is followed by the client, not requested in a header.** The `X-No-Redirect` header
  nothing reads is gone, and the token exchange and the two data calls run on a client that follows
  redirects over the same connection pool and the same cookie jar.
- **A sign-in on the operator's own page moves the app on.** That reading never counted as a
  completed sign-in, so the dialog closed and the sign-in screen stayed behind it. It counts now, and
  the line type the reading settled on is written back to the saved line.
- **The page sign-in saves its line under the real number.** The number comes from what was typed,
  the token's own claim, or the number the report was asked for, with `201…` and `01…` folded into
  one shape, and a capture with no number is not saved as a line with an empty id.
- **"تذكرني" is a real switch.** It was local state nothing read. It reads and writes the saved
  preference now, and a sign-in that is not kept still refreshes for as long as the app stays open.
  The first reading after a sign-in fills the history and the widget straight away.
- **A first load that failed says why.** The dashboard drew the shimmer for that state as well, with
  nothing coming; it shows the reason, "جرّب تاني" and "تسجيل الخروج" instead.
- **Privacy and About are the app's own.** Both opened the operator's portal, which is a page about
  their services; they are dialogs now: where the credentials go, that the password is never stored,
  that the session is sealed with the device key, and this build's version.

## 2.0.0

The same app, rebuilt on Kotlin, Jetpack Compose and Material 3, with the parts that were missing.

- **Every screen is Compose now.** The 921-line activity that rebuilt its own views is gone; the
  theme, the right-to-left direction and the navigation are one small activity, and the six screens
  are composables. Changing the appearance recomposes the app instead of rebuilding the activity, so
  the session and the reading no longer go with it.
- **A week of usage, kept on the phone.** Every reading writes one row per allowance per day into a
  local Room database, and the plan tab draws the last seven days as bars, right to left, with the
  daily average the forecast is built on. A gap in the history is spread over the days it covers
  instead of becoming a spike, and a counter that goes backwards is read as a renewed bundle.
- **It reads itself every six hours.** A WorkManager job refreshes every saved line when there is a
  network and the battery is not low, keeps the widgets current, and posts the two warnings the app
  is allowed to make: under 15% of the primary allowance, and a renewal within 48 hours. Each is said
  once per bundle cycle, both can be switched off, and Android 13+ asks for the notification
  permission first.
- **A home-screen widget in two sizes.** The small size shows the line, what is left, a progress bar
  and the days to renewal; the medium size adds the balance, when it was last read, and a control
  that reads again. Each widget remembers its own line, so a phone line and a data SIM can sit side
  by side.
- **The operator's own pages stay inside the app.** A plain-http address on the operator's domain,
  which their sign-in page hands back partway through a redirect, used to be thrown to the browser;
  it is now loaded in the app after being upgraded to https.
- **A data line leads with its largest allowance**, whichever unit each allowance arrives in, and a
  megabyte figure of a gigabyte or more is written in gigabytes with a tag that says so.
- **The forecast keeps quiet when it cannot know.** With no way to place the reading inside the
  billing cycle, the app says nothing rather than a number that looks like an answer.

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
