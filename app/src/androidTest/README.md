# UI tests on a device

```bash
./gradlew :app:connectedUitestAndroidTest
```

They run against the `uitest` build type (the debug build under the package `ch.opumlabs.opumbrowser.uitest`), never
the installed app: connected tests uninstall the app under test when they finish, and the Android Test Orchestrator
clears its data before every test, so each test starts like a fresh install (onboarding included).

- `flows/Browser.kt`: start the browser (skips the onboarding on a first start), open the menu / tab overview, type an
  address, read the tab count from the tab button ("Tab list, N"), find things by their translated labels
  (`R.string...`), so the tests work in any device language. A failed `find` saves the screen to
  `/data/local/tmp/uitest-fail.png` and lists what was on screen in the failure message.
- `flows/TestServer.kt`: a small HTTP server inside the test process (127.0.0.1, any free port), so page tests need no
  network; it records the requested paths.
- `flows/TabFlowTest.kt`: New tab adds a tab; close a card and undo; a card opens its tab and the overview closes.
- `flows/PageFlowTest.kt`: open two pages, back and forward; rotation keeps the tabs; reader mode opens and closes;
  history lists the pages and opens one.
- `flows/FindFlowTest.kt`: find in page counts the matches, steps down and up, and back closes the bar.
- `flows/ListFlowTest.kt`: a bookmark survives a restart of the browser and opens its page.
- `flows/SettingsSearchTest.kt`: search "archive" in the settings, the result opens its page with the setting shown.
- `ui/components/ComponentsUiTest.kt`: shared Compose components on their own.

The JVM unit tests stay on debug: `./gradlew :app:testDebugUnitTest` (includes `BackupCryptoTest` for the password
backup format).

Page content inside the WebView is not checked directly: the tests read the page title from the tab overview's card
and check the requests the test server got. Child views of the WebView (the start page's favourites) are not in the
accessibility tree while an accessibility service is connected, so they cannot be found by UiAutomator either.
Type addresses with `Browser.open` (it types through the input system; setting an EditText's text directly skips the
address bar's listeners).

The tests rely on accessibility labels (toolbar buttons, overview buttons, cards). A button without one is invisible to
TalkBack and to these tests alike: give new buttons a `contentDescription`.
