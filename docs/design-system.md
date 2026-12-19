# Design system

The app uses Material 3 Expressive, with Compose Multiplatform Material 3 `1.14.0-alpha01`, on Android and iOS. This page records
the tokens, the components, and the rules for using them. The code is in the `:app:ui` module (`dev.davwheat.kamereonbrowser.ui`).

Read this page before you add or change a screen.

## Principles

Material 3 Expressive draws attention with five levers: colour, shape, size, motion, and containment. Google's research found that
people spot key elements faster when a screen uses these levers on the one thing that matters, and that usability drops when a
screen uses them everywhere or removes text labels. The app applies that finding as five rules:

1. **One hero per screen.** Each screen exists to show one reading or to offer one action. Only that element gets an expressive
   shape, the hero numeral, and ambient motion. Everything else stays calm.
2. **The shape and the colour say the state before the text does.** A resting car, a charging car, and a failed call each have
   their own shape and colour role. The text then confirms it.
3. **Every action has a text label.** Icons support labels and never replace them, except for the back arrow and the close icon.
4. **Motion reports, and never decorates.** Something moves when the owner acts, when a value changes, or while the car is doing
   something. Nothing moves to fill silence.
5. **Say what the server said.** When a call fails, show the endpoint and the status. On these APIs, that's the main diagnostic.

## Colour

All colour comes from the device's dynamic palette (Material You) on Android 12 and higher. `KamereonTheme` reads it with
`dynamicLightColorScheme` and `dynamicDarkColorScheme`. On Android 8 to 11, the theme uses a fallback scheme that is seeded from
a chameleon green (`theme/Color.kt`). iOS has no dynamic palette, so the app always uses the fallback scheme there.

Never use a literal colour in a screen. Use a role from `MaterialTheme.colorScheme`, and pair every container with its own
content role, for example `onTertiaryContainer` on `tertiaryContainer`.

### What each role means in this app

| Role | Meaning | Examples |
|---|---|---|
| `surface` | The page | Screen background |
| `surfaceContainerHigh` | A group of related content | Stat tiles, list groups, the sign-in form |
| `surfaceContainerHighest` | An item inside a group, or a neutral status | Neutral status chips, command notes |
| `primaryContainer` | The hero at rest | The battery shape when the car is idle |
| `primary` | The one main action on the screen, and positive status | **Sign in**, **Start climate**, the "Plugged in" chip |
| `secondaryContainer` | Supporting emphasis, selection, and "nothing here yet" | The selected navigation item, the selected row in a list, empty states |
| `secondary` | The progress of a hold on a `secondaryContainer` button, with `onSecondary` content over the filled part | The fill of `HoldToConfirmButton` |
| `tertiaryContainer` and `tertiary` | **The car is doing something** | The hero while charging or while the climate runs, the "Charging" chip, progress waves |
| `errorContainer` | A call failed | Failed states, the status of a `4xx` or `5xx` call in the inspector |
| `onSurfaceVariant` | Secondary text | Captions, "Updated 5 min ago" |

Tertiary has one meaning: live activity. Don't use it for decoration or for a second kind of button, because the owner learns to
read it as "something is happening".

Use one accent family per screen besides primary. To separate neutral content, step through the surface containers instead of
adding borders or dividers.

## Typography

The app ships two open-source variable fonts: Google Sans Flex and Google Sans Code (SIL Open Font License; the licence
texts are in `app/ui/src/commonMain/composeResources/files/licenses/`, so both apps ship them). Every voice except the verbatim voice is Google Sans Flex. The voices
differ by the font's variable axes (width, weight, roundness, and optical size), so each has its own character without a
second typeface. A screen is easier to scan because the voices don't mix.

| Voice | Family in code | Font and axes | Used for |
|---|---|---|---|
| Headline | `DisplayFamily` | Google Sans Flex: width 68, roundness 100, optical size 144, weight 600 or 800 | Display and headline styles: car names, screen titles, sign-in welcome |
| Title | `TitleFamily` | Google Sans Flex: width 85, roundness 100, weight 600 or 800 | `titleLarge`: section headers, dialog and sheet titles |
| Interface | `LabelFamily` | Google Sans Flex: width 100, roundness 100 | `titleMedium`, `titleSmall`, and label styles: buttons, chips, tile labels, navigation |
| Reading | `TextFamily` | Google Sans Flex: width 100, roundness 0 | Body styles: explanations, list supporting text |
| Instrument | `NumeralFamily` | Google Sans Flex: width 112, roundness 100, weight 600 or 800, tabular figures | Readings from the car |
| Verbatim | `CodeFamily` | Google Sans Code | What the server sent: paths, status codes, JSON, VINs |

### The Material type scale

`KamereonTypography` keeps the sizes, line heights, and tracking of the 15 Material styles, and sets the family and weight. Each
style has an emphasised twin, for example `titleMediumEmphasized`.

| Styles | Family | Weight | Emphasised weight |
|---|---|---|---|
| `displayLarge` (57 sp) to `headlineSmall` (24 sp) | Headline | 600 | 800 |
| `titleLarge` (22 sp) | Title | 600 | 800 |
| `titleMedium`, `titleSmall`, `labelLarge`, `labelMedium`, `labelSmall` | Interface | 500 | 700 |
| `bodyLarge`, `bodyMedium`, `bodySmall` | Reading | 400 | 500 |

Use an emphasised style for the one element to notice in a group, for example the newest charge in a list. If two elements in a
group are emphasised, neither is.

Button labels always use the interface voice. `ButtonDefaults.textStyleFor` returns a headline style for large buttons, so use
`buttonLabelStyle(height)` instead: it keeps the Material size and line height, in `LabelFamily` at weight 500, or 700 for
`ActionSize.Large`. `ActionButton` does this for you.

### Styles outside the scale

Read these from `KamereonTheme.type`.

| Style | Size | Use |
|---|---|---|
| `numeralHero` | 104 sp, weight 800 | The hero reading. One per screen. |
| `numeralLarge` | 56 sp, weight 800 | The main reading of a secondary screen section, such as the target temperature |
| `numeralMedium` | 32 sp, weight 600 | The value in a stat tile |
| `numeralSmall` | 22 sp, weight 600 | Values in list rows |
| `unit` | 16 sp, weight 700 | The unit next to a `numeralMedium` or `numeralSmall` reading: %, km, °C |
| `unitLarge` | 28 sp, interface voice, weight 700 | The unit next to a `numeralHero` or `numeralLarge` reading |
| `nameplate` | 96 sp, Google Sans Flex at width 25, weight 900, roundness 0 | The car's name on its banner. One per screen. The caller stretches it vertically. The only place where an all-capitals model name from the server is shown as it is. |
| `code`, `codeEmphasized`, `codeSmall` | 13 sp and 11 sp | Verbatim server output |

Rules:

- A number that the car reported uses a numeral style. A number in a sentence uses the sentence's style.
- Put the unit in the `unit` style, or `unitLarge` beside a hero or large numeral, on the same baseline as the numeral. Don't put the unit inside the numeral string.
- Use the verbatim voice only for text that came from the server or goes to it. Don't use it to make a label look technical.
- Don't write labels in all capitals. The model name on the `nameplate` banner is the one exception.

## Shape

### Corner scale

Containers use the Material corner scale from `MaterialTheme.shapes`.

| Token | Radius | Used for |
|---|---|---|
| `extraSmall` | 4 dp | Inner corners of segmented list items |
| `small` | 8 dp | Inner corners of connected buttons |
| `medium` | 12 dp | Menus, text fields |
| `large` | 16 dp | Outer corners of a segmented list, pressed list items |
| `largeIncreased` | 20 dp | Medium floating action buttons |
| `extraLarge` | 28 dp | Tiles, cards, bottom sheets |
| `extraLargeIncreased` | 32 dp | Large hero cards |
| `extraExtraLarge` | 48 dp | Full-width hero panels |
| `full` | Pill | Buttons, chips, toolbars |

Buttons morph when pressed: a round button squares off, and a selected toggle button swaps shape family. The components do
this themselves when you use the `shapes` parameter. `ActionButton` sets it for you.

### State shapes

The Material shape library has 35 expressive shapes. The app gives twelve of them a fixed meaning in `StateShapes`
(`theme/Shape.kt`). Use them by meaning, never by look.

| Token | Shape | Meaning |
|---|---|---|
| `Resting` | 9-sided cookie | The car is idle |
| `PluggedIn` | 12-sided cookie | A cable is connected and the car isn't charging |
| `Charging` | Soft burst | The car is charging |
| `ClimateOn` | Sunny | The climate control runs |
| `ClimateOff` | Circle | The climate control is off |
| `Located` | Gem | A known position |
| `Empty` | Ghostish | The car has sent no data yet |
| `Unsupported` | Slanted | The car doesn't have the feature |
| `Failed` | Soft boom | A call failed |
| `Welcome` | Flower | Sign-in |
| `Demo` | 4-leaf clover | Demo mode |
| `Inspector` | Pixel circle | The API inspector |

Rules:

- Draw a state shape with `ShapeBadge`, which morphs between shapes when the state changes.
- Give the badge a square size. The shapes stretch to their bounds.
- Use at most one large state shape per screen region. Never use one on a repeated item, such as a list row.
- Keep text inside the middle 60% of the shape, because the outline cuts into the corners.

## Motion

The theme uses `MotionScheme.expressive()`. Read the springs from `MaterialTheme.motionScheme`, and don't write a `tween` or a
custom `spring` for an interaction.

| Spring | Damping ratio, stiffness | Use for |
|---|---|---|
| `fastSpatialSpec` | 0.6, 800 | Small controls: press squeeze, toggles, chips |
| `defaultSpatialSpec` | 0.8, 380 | Tiles, sheets, rolling digits, items that enter or leave |
| `slowSpatialSpec` | 0.8, 200 | The hero: shape morphs, full-screen changes |
| `fastEffectsSpec` | 1.0, 3800 | Colour or opacity of small controls |
| `defaultEffectsSpec` | 1.0, 1600 | Colour or opacity of tiles and text |
| `slowEffectsSpec` | 1.0, 800 | Colour of the hero |

Rules:

- **Spatial springs move and reshape things**: position, size, scale, rotation, corner radius, morph progress. They overshoot.
- **Effects springs change colour and opacity.** They never overshoot. Don't animate a colour with a spatial spring.
- A spatial spring can pass its target. Clamp a value that has a hard limit, such as a progress fraction.
- Springs keep their velocity when the target changes, so an interrupted animation stays smooth. That's why interactions don't use
  fixed durations.

### What moves, and why

| Motion | Trigger | Component |
|---|---|---|
| Digits roll up or down | A reading changed | `AnimatedNumeral` |
| The hero shape morphs and its colour cross-fades | The car's state changed | `ShapeBadge` |
| The hero shape turns slowly (one turn in 24 seconds) | The car is doing something: charging, climate on | `ShapeBadge(spinning = true)` |
| A wave runs along a progress track | A charge or a command is in progress | `LinearWavyProgressIndicator` |
| A shape cycles through forms | A short wait with no known length | `LoadingIndicator` |
| A button squares off, a tile squeezes to 96% | Press | Material buttons, `Modifier.pressSqueeze` |
| A fill slides across the button | Press and hold | `HoldToConfirmButton` |
| Neighbouring buttons make room for the pressed one | Press | `ButtonGroup` |
| The car drives in and its wheels turn | The Car screen opens, or the owner switches car | `CarIllustration` in the car banner |
| The model name shrinks from the banner into the app bar | Scroll. The position follows the scroll offset directly; it never plays by itself. | The car banner |

The only motion that runs without a trigger from the owner is the ambient motion in the third and fourth rows, and it always
means "the car is doing something".

### Navigation

The app uses the multiplatform Navigation 3. The transitions are in `NavigationTransitions`, in the `:shared` module, and take
their springs from the motion scheme.

| Move | Motion |
|---|---|
| Between the four destinations | The destinations are peers, so they swap in place: the new one fades in and grows from 94%, and the old one fades out. |
| Into a detail screen, such as a call in **Inspect** | The detail arrives from the side over a quarter of the width, while the list fades and recedes to 94%. |
| Back from a detail screen | The reverse. The system back gesture drives this exit directly, so the owner sees the list behind the detail before they commit. |

Each destination keeps its own back stack. Back from **Charge**, **Climate**, or **Inspect** goes to **Car**, and back from
**Car** leaves the app.

### Reduced motion

When the system asks for less motion, `KamereonTheme.reducedMotion` is true: on Android, when the animator duration scale is
off, and on iOS, when **Reduce Motion** is on. The theme then uses `MotionScheme.standard()`, and
`ShapeBadge` doesn't spin, and the car in the banner doesn't drive in. Motion that follows the owner's finger, such as the
model name that travels into the app bar, stays. Check `KamereonTheme.reducedMotion` before you start any other repeating animation.

## Haptics

Haptics mark the same moments as motion: the owner acted, a value stepped, a limit was reached, or an outcome arrived. A
haptic always has a visual twin and is never the only signal. All of them go through `LocalAppHaptics`
(`dev.davwheat.kamereonbrowser.ui.haptics`), so that each pattern keeps one meaning.

| Call | Meaning | Where |
|---|---|---|
| `tick()` | A value moved by one step | Temperature stepper, charge-limit slider stops, the distance unit choice |
| `confirm()` | Something the owner asked for happened | The car confirms a command |
| `reject()` | The app refused | A tap on a hold-to-confirm button; a command fails |
| `thresholdReached()` | Releasing now acts | Pull to refresh passes its trigger point |
| `startBuildUp()` and `cancelBuildUp()` | Power building | While a hold-to-confirm button is held |
| `buildUpComplete()` | The built-up power lets go | A hold completes. A beat of silence, then a thud and a click, strong enough to register after the swell. |

The build-up is one continuous vibration that swells from barely there to full strength over the hold time, with most of
the rise near the end. It isn't a run of ticks. It stops the moment the owner lets go. On Android 16 and later, on devices
that support envelope effects, the pitch rises with the strength. Other devices that can vary strength get the swell at one
pitch, and the rest stay silent. On iOS, the build-up is a run of heavy impacts, 50 ms apart, that get stronger, so they read
as one rising buzz.

On iOS, each call maps to a UIKit feedback generator:

| Call | iOS feedback |
|---|---|
| `tick()` | Selection change |
| `confirm()` | Success notification |
| `reject()` | Warning notification |
| `thresholdReached()` | Light impact |
| `buildUpComplete()` | A heavy impact, then a rigid impact |

Don't add haptics to navigation, sheets, dialogs, scrolling, the car banner, rolling numerals, progress indicators, or plain
button taps. The system covers the first three, and the rest would be noise. Sending and waiting are silent, and so is an
unconfirmed command. Every haptic follows the system's setting: touch feedback on Android, and **System Haptics** on iOS.

## Layout and spacing

Spacing uses a 4 dp grid. The tokens are in `Space` (`theme/Spacing.kt`).

| Token | Value | Use |
|---|---|---|
| `Space.xs` | 4 dp | Between a numeral and its unit |
| `Space.sm` | 8 dp | Between an icon and its label, between tiles in a grid |
| `Space.md` | 12 dp | Between buttons in a group, inside chips |
| `Space.lg` | 16 dp | Padding inside a tile |
| `Space.xl` | 24 dp | Padding inside a hero panel |
| `Space.screenEdge` | 16 dp | Between content and the screen edge |
| `Space.groupGap` | 24 dp | Between two groups on a screen |
| `Space.segmentGap` | 2 dp | Between items of a segmented list or connected buttons |

Rules:

- Group with containers, not with dividers. Related readings share a container or sit in tiles of the same colour.
- Size shows priority. Use one `ActionSize.Large` button per screen at most, `Medium` for the main action of a section, and
  `Small` for the rest. Don't mix sizes inside one button group.
- Content is left-aligned. Only a hero and a state message are centred.
- Limit body text to the width of the screen minus the edges, and limit a single-pane layout to 640 dp on wide screens.

### Screen anatomy

Every top-level screen has the same order, so that the owner always knows where to look:

1. **App bar.** The screen title in the headline voice, with a subtitle for freshness, such as "Updated 5 min ago", in a
   medium flexible app bar. The Car screen is the exception: see [The car banner](#the-car-banner).
2. **Hero.** The one reading or state of the screen.
3. **Main action**, when the screen has one.
4. **Groups** of supporting readings and secondary actions.

Navigation has four destinations with labels that are always visible: **Car**, **Charge**, **Climate**, and **Inspect**. Compact
windows use a short navigation bar, and windows of 600 dp or wider use a navigation rail.

### The car banner

The Car screen opens with a picture of the car in front of its model name. The banner is the only place that uses the
`nameplate` style.

- **Name.** The model name in capitals, stretched to about 70% of the banner's height. A short name is never made wider than
  it is tall, so that it still reads as stretched. It's drawn in `primaryContainer`, behind the car.
- **Picture.** The photo that the car's servers supply. When there's none, or it doesn't load, the banner shows
  `CarIllustration`, which takes all its colours from the scheme.
- **Scroll.** As the content scrolls, the name moves and shrinks into the app bar and its colour changes to `onSurface`. The
  car scrolls away with the content. The app bar is pinned and has no title of its own while the banner is shown.
- **Caption.** Under the banner: the owner's name for the car, when it differs from the model name, and the freshness line.
  The name wraps to two lines and hyphenates.
- **Layering.** The banner is drawn over the screen, not in the scrolling content, because the name ends up over the app bar.
  Anything that has to appear above it, such as the refresh indicator, is drawn after it at the same level.

The owner can give each car a name of up to 24 characters (`Vehicle.MAX_CUSTOM_NAME_LENGTH`) from the account sheet. The name
stays on the device. Show a car's name with `Vehicle.displayName`, which already prefers the owner's name, and allow two
lines wherever it appears.

## Components

### App components

These are in `dev.davwheat.kamereonbrowser.ui.component`.

| Component | What it is | Rules |
|---|---|---|
| `ShapeBadge` | A container in a state shape. Morphs when the shape changes, cross-fades its colour, and can spin. | The hero of a screen, or the mark of a state message. |
| `AnimatedNumeral` | A number whose digits roll to the new value. | For readings that change while the screen is open. Shows an en dash when there's no reading. |
| `StatTile` with `StatValue` | A contained reading: label, icon, value, and unit. Squeezes when pressed, if it's tappable. | Make a tile tappable only when it opens more detail. |
| `StatusChip` | A short statement of state with a tone: `Neutral`, `Active`, `Accent`, or `Problem`. | Not interactive. At most one `Active` or `Accent` chip in a row. |
| `ActionButton` | A labelled button in three sizes and three styles, with a busy state. | Always has text. While `busy`, it shows a loading indicator and ignores presses. |
| `HoldToConfirmButton` with `HoldHint` | A tonal button that acts only after a press and hold of 1.2 seconds. A `secondary` fill slides across it from start to end while the finger is down. A short tap shows a `HoldHint` line under the buttons. | For commands that can't be undone. See [Commands that need a hold](#commands-that-need-a-hold). Use `rememberHoldHintState()` and call `show` from `onReleasedEarly`. `onHoldPhase` is the one place to add feedback such as haptics. |
| `StateMessage` | The replacement for content that isn't there: `Empty`, `Unsupported`, or `Failed`. | See [States](#states). |
| `SectionHeader` | The title of a group. | Only when a group needs a name. Don't label a group whose content explains itself. |
| `CommandStatus` | The inline progress of a command: the wait line, or the `Unconfirmed` or `Failed` note. | Put it under the button that sent the command. It's a polite live region. Pass `onDismiss` so that the owner can close a note. See [Commands](#commands). |
| `ProblemNote` | A `Problem` chip, an optional message, the endpoint and status in the verbatim voice, and an optional **Try again** button. | For a failed refresh over a value that's still shown. |
| `UnsupportedTile` | One quiet tile that says the car doesn't offer a section, with **Check again**. | Replaces a whole `Unsupported` section. Never in the hero position. |
| `SectionLoading` | A `LoadingIndicator` where content will appear. | Always give it a description, such as "Loading the battery reading". |
| `ShrinkToFit` | Scales its child down, never up, so that it fits without clipping. | For hero and tile numerals at large font sizes. |
| `AppBarPullToRefreshBox` | Pull to refresh for content under a scrolling top app bar. A pull expands the bar before the indicator appears, and a swipe up hides the indicator before the bar collapses. | Use it on every screen that has a scrolling top app bar and refreshes. Put it in the `Scaffold` content and pass it the bar's scroll behaviour; don't also give the `Scaffold` the bar's `nestedScroll` modifier. It refreshes only for a drag that starts with the bar fully expanded and the content at the top. A screen that draws over its content passes its own `state` and an empty `indicator`, and shows the indicator above that drawing. |
| `CarIllustration` | A drawn side view of a small car, in scheme colours, with wheels that can turn. | The stand-in for a car's photo. Decorative: the caller describes the banner. |
| `groupedListItemColors()` | `SegmentedListItem` colours: rows on `surfaceContainerHigh`, a selected row on `secondaryContainer`. | Use for every segmented list, with `ListItemDefaults.segmentedShapes(index, count)` and `Space.segmentGap` between rows. |

### Formatters

These are in `dev.davwheat.kamereonbrowser.ui.format`. Their text comes from the `:app:ui` Compose Multiplatform string
resources. Dates and decimal numbers follow the device's locale: through `java.time.format` and `String.format` on Android, and through
`NSDateFormatter` and `NSNumberFormatter` on iOS.

| Function | Result | Notes |
|---|---|---|
| `relativeTimeText(instant)` | "Just now", "5 min ago", "Yesterday", or a date | For a time on its own. |
| `updatedText(instant)` | "Updated just now", "Updated 5 min ago" | For freshness in app bar subtitles and cards. |
| `rememberNow()` | The current time, updated every 30 seconds | Pass it to the two functions above so that the text stays right. |
| `durationText(minutes)` | "45 min", "2 h 5 min" | Null for a missing or negative duration. |
| `failureDetail(error)` | "endpoint · status", or "endpoint · no response" | The verbatim detail of a failed call. |
| `distance(km, unit)`, `distanceUnitLabel(unit)`, `distanceDescription(value, unit)`, `distanceText(km, unit)` | A whole number in the owner's unit, "km" or "mi", "248 miles", "161 mi" | See [Writing](#writing). |

The pure cores, `relativeTimeOf`, `splitMinutes`, and `distance`, have tests in `app/ui/src/commonTest`, which run on the
Android host and on the iOS simulator.

### Material components

| Need | Component | Notes |
|---|---|---|
| Related actions of equal weight | `ButtonGroup` | Two to four items, all with labels. |
| A choice between a few options | Connected `ToggleButton`s | Use `ButtonGroupDefaults.connected…ButtonShapes()`. Replaces the segmented button. |
| A list of similar items | `SegmentedListItem` | Charge history, the car switcher, inspector calls. Use `groupedListItemColors()`, because the Material default container is `surface` and the rows would have no container. |
| A short wait | `LoadingIndicator` | For waits under about five seconds, and for pull to refresh. |
| A process with known or long progress | `LinearWavyProgressIndicator` | Charging, and a command that waits for the car. |
| A value on a scale | `Slider` with `rememberSliderState` | The charge limit. |
| Text input | `OutlinedTextField` with `TextFieldState` | Sign-in. |
| Choices that don't fit the screen | `ModalBottomSheet` | The car switcher, a call's detail in the inspector. |
| A result that needs no decision | `Snackbar` | "Climate started". |

Don't use the deprecated components that these replace: the segmented button, the bottom app bar, `ListItem` with
`headlineContent`, `TextField` with a `value` string, or `Slider` with a `value` float.

### Icons

Icons are Material Symbols in the Rounded style, as vector drawables named `sym_NAME` and `sym_NAME_fill1` in the `:app:ui` Compose resources
(`Res.drawable.sym_NAME`). Use the
outlined icon by default, and the filled icon for a selected or active state. Decorative icons have a null content description.

## States

Every piece of data from the car is a `Loadable`, and each case has one presentation.

| `Loadable` | Presentation |
|---|---|
| `Idle`, `Loading` | `SectionLoading` where the content will appear. No skeletons. |
| `Ready` | The content. With `refreshing`, the content stays and the pull-to-refresh indicator shows. |
| `Empty` | `StateMessage(StateKind.Empty)`: say that the car has sent nothing yet, and what would change that. |
| `Unsupported` | `StateMessage(StateKind.Unsupported)` for a whole screen, or `UnsupportedTile` for a section: say that this car doesn't offer the feature. Offer **Check again**. |
| `Failed` | With a stale value: the content, plus a `ProblemNote`. Without one: `StateMessage(StateKind.Failed)` with the endpoint and the status in the verbatim voice, and **Try again**. |

A whole section that is `Unsupported` collapses into one quiet tile. It never takes the hero position.

### Commands

A command to the car is slow, and an accepted command isn't a successful one. Every command shows the same four steps, and
`CommandStatus` draws the inline ones:

| `CommandProgress` | Presentation |
|---|---|
| `Sending` | The button is busy. |
| `WaitingForCar` | The button stays busy. A line under it says "Waiting for the car to answer", with a wavy progress indicator in `tertiary`. With reduced motion, the wave is flat. |
| `Confirmed` | A snackbar names the result with the same verb as the button: **Start climate** leads to "Climate started". |
| `Unconfirmed` | An inline note: "Sent, but the car hasn't confirmed it. Check again in a few minutes." |
| `Failed` | An inline note on `errorContainer` with the endpoint and the status in the verbatim voice. |

The repository forgets a command when a screen dismisses it, so each ViewModel keeps its own copy of the last unconfirmed or
failed result. Every feature follows the same rules: the ViewModel dismisses the command in the repository as soon as it
ends; a confirmation goes to the snackbar; an unconfirmed or failed result stays until the owner closes its note, sends the
same command again, or switches car.

A command that wakes the car, such as **Ask the car for its position**, says so before the owner presses it, because it uses the
12 V battery and the car's data allowance.

### Commands that need a hold

A command that makes the car do something noticeable in the real world, and that can't be undone, uses
`HoldToConfirmButton`. **Flash lights** and **Sound horn** are the examples: a horn sounded by a pocket tap can't be taken
back.

- Say that the button needs a hold before the owner presses it, in the text above the buttons, for example "Hold a button
  until it fills". Keep the label the plain command, such as **Sound horn**.
- The fill follows real time, so it runs linearly over the hold time. This is the one interaction that uses a fixed duration.
  The release, the spring back, and the completion flourish use motion-scheme springs.
- A short tap or an early release sends nothing. The fill springs back, the button nudges towards its end, and a `HoldHint`
  line says what to do, such as "Hold to sound the horn". The hint is a polite live region and hides itself after four
  seconds.
- Dragging off the button or scrolling cancels the hold without a hint. A vertical drag that starts on the button scrolls
  the page.
- TalkBack, Switch Access, and keyboards activate the button directly, because a timed hold would lock them out. Enter,
  Space, and the D-pad centre key confirm on key-up. While a hold runs, the button's state description is "Holding".
- With reduced motion, the fill stays, because it reports progress. The nudge and the flourish don't play.

## Writing

- Name things as the owner sees them: "Charge limit", not "minimum-charge-limit".
- A button says what it does: **Start climate**, not **OK**. The result uses the same verb.
- Use sentence case everywhere.
- An error says what happened and what to do next. It doesn't apologise.
- An empty state says how the content gets there.
- Use the units as the car reports them, °C and kWh, except for distance.

Distances follow the owner's choice of kilometres or miles, which they set in the account sheet on the Car screen. The API
reports kilometres, and the models stay in kilometres. A ViewModel that shows a distance reads `DistanceUnit` from
`DisplayPreferencesRepository` into its UI state, and the screen converts it with `distance(km, unit)` and labels it with
`distanceUnitLabel(unit)`. Never hard-code "km". Give a distance reading a content description from
`distanceDescription(value, unit)`, so that TalkBack reads "248 miles", not "248 mi".

## Accessibility

- Every interactive element is at least 48 dp in each direction, including extra-small controls.
- Colour never carries a state alone. A shape, an icon, or text always says the same thing.
- A hero reading has one content description for the whole reading, for example "Battery 62 percent, charging".
  `AnimatedNumeral` already merges its digits.
- Loading indicators have a content description.
- Text scales with the system font size. Hero numerals can shrink to fit, and never clip.
- Dynamic colour keeps contrast through the role pairs. The system contrast setting applies on Android 14 and higher.

## Change the system

- To add a colour meaning, add a row to the role table first. If two rows would use the same role for different meanings, choose
  another role.
- To add a state shape, add it to `StateShapes` with a name that says the meaning, and add a row to the shape table.
- To add a text style, check that no existing voice fits. Add it to `ExtendedTypography`, never as a one-off `TextStyle` in a screen.
- A component belongs in `:app:ui` when two features use it. Until then, keep it in the feature.
