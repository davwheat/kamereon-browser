# Design system

The app uses Material 3 Expressive with Compose Multiplatform on Android and iOS. Concrete tokens and components live in
`:app:ui` (`theme`, `component`, `format`, `haptics`).

## Principles

1. **One hero per screen.** One main reading or action gets an expressive shape, the hero numeral, and ambient motion.
2. **Shape and colour show state; text confirms it.** Never rely on colour alone.
3. **Label every action.** Exceptions: back arrow and close icon.
4. **Motion reports change.** Animate only when the user acts, a value changes, or the car is actively doing something.
5. **Show what the server said.** Failed calls display the endpoint and status.

## Colour

Use `MaterialTheme.colorScheme` roles, never literal colours, and pair each container with its matching content role. Dynamic
colour is used on Android 12+; elsewhere the fallback scheme in `Color.kt` applies.

| Role | Meaning |
|---|---|
| `surfaceContainerHigh` | Group of related content |
| `surfaceContainerHighest` | Item inside a group, or neutral status |
| `primaryContainer` | Hero at rest |
| `primary` | Primary action and positive status |
| `secondaryContainer` | Selection, supporting emphasis, empty states |
| `tertiary`, `tertiaryContainer` | Active car state (e.g. charging) — reserve for this |
| `errorContainer` | Failed call |

Separate content with surface containers rather than borders or dividers.

## Typography

Interface text uses Google Sans Flex; server output uses Google Sans Code. Voices in `Type.kt` differ by variable font axes.

- Use `KamereonTheme.type` numeral styles for car readings; inline numbers in sentences keep the sentence style.
- Pair units with `unit` or `unitLarge`, aligned to the numeral baseline.
- Reserve code styles for server requests and responses.
- Limit `numeralHero` and `nameplate` to once per screen.
- Emphasise at most one element per group.
- Use sentence case (the car banner model name is the only all-caps text).

## Shape

`StateShapes` maps each expressive shape to one meaning (e.g. `Charging`, `Unsupported`). Pick by meaning, not looks.

- Draw state shapes square with `ShapeBadge`.
- Limit large state shapes to one per screen region; never use them in repeated rows.
- Keep text inside the central 60% of the shape.

Use `MaterialTheme.shapes` corner sizes for other containers.

## Motion

- Use `MaterialTheme.motionScheme` springs instead of custom `tween` or `spring` specs. Exception: `HoldToConfirmButton`'s
  real-time fill.
- Use spatial springs for position, size, and shape; effects springs for colour and opacity.
- Spatial springs overshoot — clamp bounded values such as progress fractions.
- Respect `KamereonTheme.reducedMotion` before starting repeating animations. Direct drag/scroll motion can stay.

## Haptics

Send haptics through `LocalAppHaptics` so each pattern keeps one meaning: value steps, limits hit, and command success or
failure. Always pair a haptic with a visual change.

Do not add haptics to navigation, sheets, dialogs, scrolling, or plain button taps.

## Layout

- Use `Space` tokens (4 dp grid).
- Top-level screen order: app bar, hero, primary action, then supporting groups.
- At most one `ActionSize.Large` button per screen; don't mix sizes inside a button group.
- Align content to start; centre only heroes and state messages.
- Cap single-pane width at 640 dp. Windows 600 dp or wider use a navigation rail.

## States

Every value from the car is wrapped in `Loadable`:

| State | Presentation |
|---|---|
| `Idle`, `Loading` | `SectionLoading` with a description |
| `Ready` | Content (kept visible during refresh) |
| `Empty` | `StateMessage` explaining there's no data yet and what populates it |
| `Unsupported` | `UnsupportedTile` for a section, or full-screen `StateMessage`, with **Check again** |
| `Failed` | `ProblemNote` over stale data, or `StateMessage` with **Try again** |

### Commands

`CommandStatus` renders progress directly under the button that sent the command:

| Progress | Presentation |
|---|---|
| `Sending`, `WaitingForCar` | Button stays busy |
| `Confirmed` | Snackbar echoing the button verb (**Start climate** → "Climate started") |
| `Unconfirmed`, `Failed` | Inline note until dismissed, retried, or the user switches car |

- Before a command that wakes the car, warn that it uses the 12 V battery.
- Use `HoldToConfirmButton` for noticeable, irreversible actions (e.g. **Sound horn**). Tell the user above the button to
  hold it. Assistive technologies and keyboards trigger it without holding.

## Writing

- Use plain user-facing terms ("Charge limit", not "minimum-charge-limit").
- Label buttons with their action (**Start climate**, not **OK**).
- Errors explain what happened and what to do next.
- Format distances with the `distance` helpers (respecting km/mi preference); keep other values in the car's units.

## Accessibility

- Minimum 48 dp touch targets on interactive elements.
- Single content description on hero readings (e.g. "Battery 62 percent, charging").
- Describe distances with `distanceDescription` so screen readers say "miles", not "mi".
- Support system font scaling. Hero numerals may shrink to fit, but must never clip.

## Extending the system

- Check existing colour meanings and state shapes before adding new ones, and update this doc when you do.
- Add text styles to `ExtendedTypography`, not inline on screens.
- Move a component to `:app:ui` once a second feature needs it.
