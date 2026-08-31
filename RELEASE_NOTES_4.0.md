# LiteHome 4.0

## r10

- Prefer district/county-level city names returned by weather lookup, so Gaobeidian is not shown as Baoding.
- Use the weather service's district-aware IP lookup first, with the previous IP service as fallback.
- Search the administrative-region API for cities and counties and save the exact adcode.

## r9

- Reuse the existing HomeActivity for HOME intents instead of creating a new launcher instance.
- Stop rescanning apps and resetting the wallpaper cache on every resume, removing the HOME flash.

## r8

- Add focus scale presets (5%, 10%, 15%, 20%, 25%), defaulting to 15%.
- For scale and duration, Left/Right changes the pending value and OK explicitly saves it.
- Keep setting changes inline and remove duration popups.

## r7

- Keep focused app cards at exactly 1.15x size.
- Accept TV OK/center, Enter, numpad Enter and common controller confirm buttons in Settings.
- Remove the animation-duration change toast; the selected value updates inline without a popup.

## r6

- Add a remote-friendly focus animation duration setting: off, 100, 200, 300, 400 or 500 ms.
- Keep 300 ms as the default and apply changes when returning to the home screen.

## r5

- Extend the 15% focus-and-rebound transition to 300 ms for a more visible animation.

## r4

- Focused cards settle at exactly 1.15x size with a fast 100 ms transition.
- Add a restrained overshoot before settling for a light rebound effect.

## r3

- Increase focused-card scale and use a smooth 210 ms ease-in-out transition.
- Remove the selected card's white outline; retain icon-edge colour, gentle lift and shadow.

## r2

- Restore each app card's original icon-edge colour instead of replacing every card with a
  uniform dark theme surface. Focus keeps that colour and only adds a subtle lift and outline.

## Improvements

- Resolve automatic location independently from weather-provider availability.
- Parse nested IP province/city responses and remove administrative suffixes.
- Use a fast Chinese weather endpoint first, with the existing service as fallback.
- Replace upward-biased focus lift with smooth, centered, equal scaling.
- Refine cards with neutral surfaces, softer shadows, thinner outlines, smaller radii,
  calmer typography, and consistent hairline borders.
- Keep direct pointer hit testing, mouse gestures, remote navigation, weather search,
  wallpaper selection, and boot-app selection from LiteHome 2.5.

## Versioning

- Display version starts at 4.0.
- Android versionCode remains monotonic for reliable upgrades.
