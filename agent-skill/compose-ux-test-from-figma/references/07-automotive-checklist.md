# 07. Checklist for in-car apps

For apps in the head unit, passenger or rear display, especially in premium cars with their own HMI guide. Use it in Phases 1 and 3 to find UX items that Figma does not draw.

**Order of authority:** OEM HMI guide and requirements → Figma → platform guidelines below. If the OEM value differs, use the OEM value and record its source. Do not assume facts about a brand's displays, input devices or themes: ask, or read them from the device.

## 1. Platform guideline values

| Topic | Value | Source |
|---|---|---|
| Touch target, AAOS Design for Driving | at least 76 x 76dp | [Sizing](https://developers.google.com/cars/design/automotive-os/design-system/sizing) (read through a search summary; confirm on the page) |
| Touch target, quality guideline | at least 64dp | [Car app quality](https://developer.android.com/docs/quality-guidelines/car-app-quality) UX-1 |
| Space between targets and to screen edges | at least 24dp | same, UX-2 |
| Font size | at least 24sp | same, UX-3 |
| Reaction to an app button | at most 2 s | same, DR-1 |
| App launch / content load | at most 10 s | same, DR-2 / DR-3 |
| Not hidden by system bars or cutouts | always | same, AR-1 |
| No dead ends | always | same, AN-1 |
| Contrast of normal / large text | 4.5:1 / 3:1 | WCAG 2.x AA |

Each car app quality ID applies only to the app categories listed next to it on that page. UX-1 to UX-3 are listed for video, games and browsers; for other apps they are good defaults, not rules. The page changes, so check it again.

## 2. Situations to turn into items

| Area | Ask | Usual method |
|---|---|---|
| **Displays** | Which sizes, shapes and densities? Ultra-wide? Passenger or rear display with the same app? | `auto` with `ForcedSize` per size |
| **System bars, cutouts** | Bars on the side? Curved edges or cutouts? | `manual` on the target; layout logic can be `auto` |
| **Day / night** | Does every screen exist in both? Does a switch mid-use keep the state? | `auto` |
| **Brand themes** | Several brands or trims from one code base? | `auto`: run the UI tests once per theme |
| **Glance and reach** | Is the main value readable at a glance? Are the targets big and far enough apart? | sizes `auto`, judgement `manual` |
| **Rotary / touchpad / hard keys** | Can everything be reached without touch? Is the focus visible? Does back work? | focusable `auto`; order and highlight `manual` |
| **Languages** | Longest translation? Right-to-left markets? Units (°C/°F, km/mi)? | `auto` with `Locales`, `LayoutDirection` |
| **Font scale** | Which maximum does the product support? | `auto` with `FontScale` |
| **Vehicle signals** | Unavailable, late, rejected, changed from elsewhere? Ignition off? | `auto` with a fake source, plus one `manual` run on the bench or car |
| **Driving** | What happens when the car starts moving, and when it stops? | see section 3 |
| **Interruptions** | Reverse camera, call, navigation prompt, voice assistant? | `manual` on the target |
| **Users** | Does each driver get their own data? Guest? | `manual`, or `auto` on an AAOS emulator |
| **Motion** | Duration and easing as designed? Smooth on the target? | end state `auto`; smoothness `manual` |
| **Response time** | Visible reaction within the limit on real hardware? | measured on the target, not on the JVM |

## 3. Driving restrictions

- An activity that is not marked `distractionOptimized` is covered by the system while driving. Its item is `manual`: check that it is covered when moving and returns with its state when parked.
- An app that stays visible while driving must follow `CarUxRestrictions`. The flags are `NO_DIALPAD`, `NO_FILTERING`, `LIMIT_STRING_LENGTH`, `NO_KEYBOARD`, `NO_VIDEO`, `LIMIT_CONTENT`, `NO_SETUP`, `NO_TEXT_MESSAGE` and `NO_VOICE_TRANSCRIPTION` (each prefixed with `UX_RESTRICTIONS_`). Create one UX item per flag that affects the app. If the restriction reaches the Composable as part of its state, these items are `auto`.
- To simulate driving on the emulator, open **Extended controls** and set a speed above zero and a gear other than P ([guide](https://developer.android.com/training/cars/testing/emulator)). Never test driving behavior on a public road.

## 4. Rotary

- The emulator has a **Car rotary** panel in Extended controls.
- On userdebug/eng builds, `adb shell cmd car_service inject-rotary` sends one counterclockwise step and `-c true` one clockwise step ([AOSP rotary guide](https://source.android.com/docs/automotive/hmi/rotary_controller/app_developers); not run while preparing this skill).
- That guide also changes a secure system setting. **Do not** change system settings without the user's agreement.
- The guide describes the Android View system. Check how focus behaves for Compose on your target.

## 5. Confidentiality

Unreleased vehicle designs are usually confidential. Do not paste screenshots, node names or requirements into public issues, search engines or third-party services, and check with the user before committing Figma dumps to a shared repository.
