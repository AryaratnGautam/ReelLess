# Google AI Studio Build prompt - ReelLess for Android

**Before using this prompt:** Open Google AI Studio Build, select the **Android** build option/chip, attach `ReelLess_Technical_Plan.pdf`, then paste the prompt below. Ask the agent to implement the complete Android project, not a web prototype.

---

You are the senior Android engineer responsible for building **ReelLess**, a polished Android application. Treat the attached `ReelLess_Technical_Plan.pdf` as the product and engineering specification. Read it completely before coding. Implement the real project, compile it, run the available tests, and fix build errors. Do not stop after producing mockups or a product explanation.

## 1. Critical product scope and honest behavior

ReelLess is a **dedicated filtered browsing experience for Instagram's website**. It is not an Instagram client, is not affiliated with Meta or Instagram, and must not claim to modify or remove features from the official Instagram Android app.

The app opens `https://www.instagram.com/` inside an Android WebView and attempts to hide Instagram Reels UI in that WebView only. The filtering operates on the rendered page DOM and navigation paths. It must not use Instagram private APIs, reverse-engineer private endpoints, scrape account data, decrypt traffic, bypass access controls, or modify the installed Instagram app.

Instagram may restrict sign-in or parts of its site in embedded WebViews, and its HTML/CSS structure may change at any time. Be transparent about this. Do not spoof browser identity or try to bypass an Instagram restriction. If sign-in or core browsing is blocked in WebView, show a clear compatibility message and explain that opening the standard browser may work but will not be filtered by ReelLess. Do not claim complete or permanent Reels removal.

Never ask for, collect, store, or transmit an Instagram password. Authentication must occur only on Instagram's own website inside the WebView. Do not add an app login, analytics, ads, cloud backend, Firebase, Gemini API calls, or account synchronization. Store only ReelLess preferences locally.

## 2. Required technology

- Native Android application written in Kotlin.
- Jetpack Compose and Material 3 for all native app screens.
- AndroidX WebKit for WebView capabilities, including `WebViewCompat.addDocumentStartJavaScript` when supported.
- Android WebView for `www.instagram.com`.
- Preferences DataStore for local settings.
- A simple MVVM / repository structure, with clear separation between UI, browser host, filter engine, and settings.
- One application module named `app`, with a standard Gradle wrapper (`gradlew`, `gradlew.bat`, wrapper files) so GitHub Actions can run `:app:assembleDebug`.
- Use current stable Android/Compose/AndroidX dependency versions compatible with the available Android toolchain. Do not invent dependency versions; use the toolchain's verified stable versions and make the project compile.
- Choose a stable application ID such as `app.reelless.android`, a human-readable app name `ReelLess`, and a sensible minSdk (26 or the lowest level supported cleanly by the chosen dependencies).

## 3. Product screens

Create a refined, calm, distraction-free visual design. Use a restrained neutral palette, one accent color, legible typography, accessible contrast, Material 3 components, responsive layouts, and proper loading/error/empty states. Avoid using Instagram or Meta logos or copying their branding.

### A. Welcome / first-run screen
- Explain in plain language that ReelLess filters Instagram's website inside its own browser and does not change the official Instagram app.
- Explain that WebView compatibility depends on Instagram and may change.
- Include a clear Continue button and a privacy note: settings are stored locally; ReelLess does not collect Instagram credentials.

### B. Home screen
- App name and status: `Filtered browsing` / `Filtering enabled`.
- Primary button: `Open filtered Instagram`.
- Show concise status explaining this is the website experience, not the native Instagram app.
- Provide Settings and Privacy / Compatibility access.

### C. Filtered browser screen
- Embed a full-size Android WebView.
- Native top app bar with back, home, reload, and a compact filtering-status indicator.
- Show loading progress and readable network / WebView error states.
- Add a small native notice when a Reel route is redirected: `Reels are hidden in ReelLess`.
- Preserve Android back behavior: WebView history first, then return to ReelLess home.
- Do not expose JavaScript-to-native bridges to Instagram pages.

### D. Settings screen
Use persistent switches (all enabled by default):
1. Hide Reels navigation entries.
2. Hide Reels cards in feed / Explore / profile surfaces.
3. Block direct Reels routes.
4. Show a brief blocked-Reels notice.

Also include:
- `Clear Instagram website data` with a confirmation dialog. Clear WebView cookies and cache/site data as safely as supported, and explain that this signs the user out.
- `Reset settings`.
- A compatibility and limitations section.
- A privacy section.

### E. Diagnostics / compatibility screen
- Show whether the current WebView page is on an allowed Instagram origin.
- Show a simple local count of matching Reels links/cards hidden during this session, if available.
- Show the last filter initialization result and WebView compatibility status.
- Do not store page contents, usernames, messages, URLs containing account-specific query values, or browsing history in diagnostics.

## 4. WebView implementation and security

Build the WebView as a dedicated component/controller, not directly inside composables with scattered settings. Keep the WebView alive across Compose recompositions and manage its lifecycle carefully.

Use an explicit host allow-list for `instagram.com` and `www.instagram.com` (and only add another Instagram-owned host if a real tested requirement exists). Keep navigation on approved HTTPS Instagram origins inside the WebView. Open non-Instagram links in the user's external browser only after clear user navigation. Reject non-HTTPS top-level navigation. Do not load arbitrary local files into the Instagram WebView.

Configure WebView conservatively:
- JavaScript enabled only because Instagram's website requires it.
- DOM storage enabled only if required by the website.
- Mixed content blocked (`MIXED_CONTENT_NEVER_ALLOW`).
- File access and content access disabled.
- Universal access from file URLs disabled.
- Safe Browsing enabled where available.
- Use HTTPS only and validate every top-level navigation host.
- Do not add `addJavascriptInterface` for Instagram content.
- Do not disable TLS/certificate checks, pin certificates, intercept/decrypt HTTPS, or install a custom CA.
- Avoid broad third-party cookie permissions. Use the least permissive cookie behavior that allows normal first-party site operation; document any exception and its reason.

For filter injection:
1. Prefer `WebViewCompat.addDocumentStartJavaScript` if `WebViewFeature.DOCUMENT_START_SCRIPT` is supported. Register scripts only for explicit Instagram origin rules, before calling `loadUrl`.
2. Keep the document-start script small; wait for DOM availability before running DOM operations.
3. Provide a safe fallback using `WebViewClient.onPageFinished` and `evaluateJavascript` if document-start injection is unavailable. Re-run idempotently after SPA route changes and page updates.
4. The filter script must run only on allowed Instagram origins. It must not run on any other website.
5. No app-native JavaScript bridge is required. Do not add one merely for convenience.

## 5. Reels filtering behavior

Implement a small, isolated, testable filter engine. The HTML structure of Instagram is undocumented and can change, so selector rules must be conservative, centralized, and easy to update. Do not claim the selectors are stable or guaranteed.

The filter engine should:
- Identify Reels using specific path patterns such as `/reel/<shortcode>/` and `/reels/...`, rather than hiding every video or every `video` element.
- Hide Reels navigation links and Reels-specific entry points when the corresponding setting is enabled.
- Hide a feed / Explore / profile card only when it contains a confidently identified Reels destination. Prefer hiding the smallest safe Reels-specific card/container; do not hide an entire page section or unrelated post because it contains a video.
- Preserve ordinary image posts, carousel posts, Stories, profiles, search, and Direct Messages as far as Instagram's website itself supports them.
- Detect client-side navigation: observe `popstate`, and use a carefully implemented, reversible/idempotent history route monitor for `pushState` / `replaceState` if needed.
- Use a `MutationObserver` to handle dynamically inserted content. Debounce/throttle work and avoid repeatedly scanning the entire document on every mutation.
- When direct navigation reaches a known Reels-only route, redirect to Instagram's home route on the same approved origin and show the native blocked notice. Do not redirect unrelated routes.
- Respect each settings switch immediately; disabling a filter should restore visibility where practical without forcing a full sign-out.
- Be fail-safe: if filtering fails, keep the website usable, report `Filtering may not be active`, and do not hide unrelated content.

Keep selectors and route matching in one clearly named module, for example `ReelsFilterScript.kt` or a bundled local script asset. Include comments describing the limits of DOM heuristics. Write unit tests for the route classifier and settings-to-script configuration.

## 6. Suggested project structure

Use a clean, maintainable structure similar to:

```text
app/
  src/main/
    AndroidManifest.xml
    java/app/reelless/android/
      MainActivity.kt
      ReelLessApp.kt
      navigation/
      ui/home/
      ui/browser/
      ui/settings/
      ui/diagnostics/
      browser/InstagramWebViewHost.kt
      browser/InstagramNavigationPolicy.kt
      filtering/ReelsFilterScript.kt
      filtering/ReelsRouteMatcher.kt
      settings/SettingsRepository.kt
      settings/SettingsViewModel.kt
      privacy/
    res/
  src/test/...
  build.gradle.kts
build.gradle.kts
settings.gradle.kts
gradle/wrapper/...
gradlew
gradlew.bat
```

You may improve the structure while keeping the single `:app` module and expected build task.

## 7. Manifest and permissions

Use only the permissions that are genuinely needed. `INTERNET` is required for the Instagram website. Do not request Accessibility Service, VPN, overlay, contacts, SMS, microphone, camera, location, or broad storage permissions. Do not add a foreground service. Set cleartext traffic to disabled. Use an app label and launcher icon that do not imitate Instagram.

## 8. Testing and acceptance criteria

Create unit tests for route classification, settings behavior, and script generation. Add UI tests for the onboarding, home, and settings screens where practical. Add a local HTML test fixture (not a live Instagram dependency) that contains: a normal image post, a regular video post without a Reel destination, a Reel link/card, Stories, and a profile link. Verify that only Reels-specific elements are hidden by default and ordinary video/posts remain.

Before declaring completion:
- Build the project successfully with `./gradlew :app:assembleDebug`.
- Run unit tests (`./gradlew testDebugUnitTest` or the appropriate generated task).
- Verify back navigation and orientation/recomposition behavior.
- Verify WebView only loads approved HTTPS Instagram hosts in-app.
- Verify that a non-Instagram external link is not silently loaded inside the filtered WebView.
- Verify filter toggles persist after app restart.
- Verify Clear website data resets the WebView session and explains sign-out.
- Test on an emulator and, if possible, a real Android device.
- Manually validate whether Instagram permits sign-in and basic site usage in this embedded WebView. If it does not, clearly report that limitation rather than attempting to bypass it.
- Do not claim 100% removal or guarantee compatibility with Instagram's future UI.

## 9. GitHub Actions build compatibility

Ensure the project includes the Gradle wrapper and that this task works from a clean checkout:

```bash
./gradlew --no-daemon clean :app:assembleDebug
```

The repository will receive a GitHub Actions workflow at `.github/workflows/android-apk.yml`. It uses a Linux runner, JDK 17, Gradle setup/cache, `:app:assembleDebug`, and uploads `app/build/outputs/apk/debug/*.apk` as a downloadable workflow artifact. Do not require signing secrets for the debug build. The debug APK is for testing, not a Play Store release.

## 10. Final response from you

When implementation is complete, report:
1. What screens and filtering features were actually built.
2. The final project structure and application ID.
3. Whether the Gradle debug build and tests passed (include real results; do not fabricate).
4. The exact APK output path.
5. Any known Instagram WebView login / DOM selector limitations that remain.
6. Instructions to export/download the source ZIP from AI Studio's Code view, put the project in a GitHub repository, add `.github/workflows/android-apk.yml`, and push. Do not claim GitHub is automatically synchronized unless the current UI demonstrably supports it.

Start by reading the attached PDF, then implement the complete app. Do not return only a plan.
