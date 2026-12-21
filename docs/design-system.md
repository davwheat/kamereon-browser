# Design system

The app uses Material 3 Expressive with Compose Multiplatform on Android and iOS. This page describes the rules that the code
can't show. For the values and the components, see the `theme`, `component`, `format`, and `haptics` packages in the `:app:ui`
module.

## Principles

1. **One hero per screen.** Each screen shows one main reading or action. Only that element gets an expressive shape, the hero
   numeral, and ambient motion.
2. **Shape and colour show the state, and text confirms it.** Never rely on colour alone.
3. **Every action has a text label.** The exceptions are the back arrow and the close icon.
4. **Motion reports a change.** Something moves only when the owner acts, a value changes, or the car is doing something.
5. **Show what the server said.** When a call fails, show the endpoint and the status.

## Colour

Use the roles in `MaterialTheme.colorScheme`, never a literal colour, and pair each container with its own content role. The
scheme is dynamic on Android 12 and higher. Elsewhere, the app uses the fallback scheme in `Color.kt`.

| Role | Meaning in this app |
|---|---|
| `surfaceContainerHigh` | A group of related content |
| `surfaceContainerHighest` | An item inside a group, or a neutral status |
| `primaryContainer` | The hero at rest |
| `primary` | The main action, and positive status |
| `secondaryContainer` | Selection, supporting emphasis, and empty states |
| `tertiary`, `tertiaryContainer` | The car is doing something, such as charging. Don't use these roles for anything else. |
| `errorContainer` | A call failed |

Separate content with surface containers, not with borders or dividers.

## Typography

All text uses Google Sans Flex, except for server output, which uses Google Sans Code. The voices in `Type.kt` differ by the
font's variable axes.

- Use a numeral style from `KamereonTheme.type` for a reading from the car. A number inside a sentence uses the sentence's
  style.
- Put the unit in the `unit` or `unitLarge` style, on the numeral's baseline.
- Use the code styles only for text that the server sends or receives.
- Use `numeralHero` and `nameplate` once per screen at most.
- Emphasise one element in a group at most.
- Use sentence case. The model name in the car banner is the only text in all capitals.

## Shape

`StateShapes` gives each expressive shape one meaning, such as `Charging` or `Unsupported`. Choose a shape by its meaning, not
by its look.

- Draw state shapes with `ShapeBadge`, at a square size.
- Use one large state shape per screen region at most, and never use one in a repeated item.
- Keep text inside the middle 60% of the shape.

For other containers, use the corner sizes in `MaterialTheme.shapes`.

## Motion

- Use the springs in `MaterialTheme.motionScheme`. Don't write a custom `tween` or `spring` for an interaction. The fill of
  `HoldToConfirmButton`, which follows real time, is the exception.
- Use spatial springs for position, size, and shape, and effects springs for colour and opacity.
- Spatial springs overshoot. Clamp a value that has a hard limit, such as a progress fraction.
- Check `KamereonTheme.reducedMotion` before you start a repeating animation. Motion that follows the owner's finger can stay.

## Haptics

Send haptics through `LocalAppHaptics`, so that each pattern keeps one meaning. Use them when a value steps, a limit is
reached, or a command succeeds or fails. Always pair a haptic with a visual change.

Don't add haptics to navigation, sheets, dialogs, scrolling, or plain button taps.

## Layout

- Use the `Space` tokens, which follow a 4 dp grid.
- Order a top-level screen as follows: app bar, hero, main action, and then groups of supporting content.
- Use one `ActionSize.Large` button per screen at most, and don't mix sizes in a button group.
- Align content to the start. Centre only a hero or a state message.
- Limit a single-pane layout to 640 dp. Windows of 600 dp or wider use a navigation rail.

## States

Every value from the car is a `Loadable`. Show each case as follows:

| State | Presentation |
|---|---|
| `Idle`, `Loading` | `SectionLoading`, with a description |
| `Ready` | The content. It stays visible during a refresh. |
| `Empty` | `StateMessage`: say that there's no data yet, and what adds some |
| `Unsupported` | `UnsupportedTile` for a section, or `StateMessage` for a whole screen, with **Check again** |
| `Failed` | `ProblemNote` over an earlier value, or `StateMessage` when there's none, with **Try again** |

### Commands

`CommandStatus` shows a command's progress under the button that sent it.

| Progress | Presentation |
|---|---|
| `Sending`, `WaitingForCar` | The button stays busy |
| `Confirmed` | A snackbar that uses the button's verb: **Start climate** leads to "Climate started" |
| `Unconfirmed`, `Failed` | An inline note that stays until the owner closes it, repeats the command, or switches car |

- Before the owner sends a command that wakes the car, say that it uses the 12 V battery.
- Use `HoldToConfirmButton` for a noticeable action that the owner can't undo, such as **Sound horn**. Say in the text above
  the button that it needs a hold. Assistive technologies and keyboards activate it without a hold.

## Writing

- Use the owner's words: "Charge limit", not "minimum-charge-limit".
- Name a button after its action: **Start climate**, not **OK**.
- In an error, say what happened and what to do next.
- Show distances with the `distance` functions, which follow the owner's choice of kilometres or miles. Other values keep the
  car's units.

## Accessibility

- Make every interactive element at least 48 dp in each direction.
- Give a hero reading one content description, such as "Battery 62 percent, charging".
- Describe distances with `distanceDescription`, so that a screen reader says "miles", not "mi".
- Let text scale with the system font size. A hero numeral can shrink to fit, but it must not clip.

## Extend the system

- Before you add a colour meaning or a state shape, check that no existing one fits, and update this page.
- Add text styles to `ExtendedTypography`, not to a screen.
- Move a component to `:app:ui` when a second feature needs it.
