# Lite Home 2.5

## Fixed

- Discover and launch both `LEANBACK_LAUNCHER` TV apps and regular launcher apps.
- De-duplicate packages and remember the exact selected activity for home shortcuts.
- Add paging for more than 20 installed apps in the drawer, shortcut picker, and boot-app picker.
- Guard every loading and empty-list path to prevent early-keypress crashes.
- Make boot-app selection explicitly single-choice and save it with the OK key.
- Keep the 2.4 boot selection compatible and ignore stale boot requests.
- Add an explicit uninstall action that opens Android's system confirmation screen.
- Anchor the all-apps context menu to the focused icon and keep that icon highlighted.
- Compact and refill home shortcuts automatically after an application is uninstalled.
- Make vertical D-pad movement choose the nearest icon when the final grid row is incomplete.
- Remove the white outline from the home weather card.
- Normalize extended weather conditions to Chinese and suppress unknown English service text.
- Restore weather-state icons for sunny, cloudy, rain, snow, thunder, and fog conditions.
- Add TV keyboard city search and center every row of preset city cards.
- Animate old and new app focus together with a short lift, soft shadow, and focus outline.
- Add a subtle slide/fade when D-pad navigation crosses an app-grid page boundary.
- Continue focus motion from its current state during rapid remote-control key presses.
- Start the selected app one second after LiteHome gains focus on cold boot or standby wake.
- Detect hot TV wake-ups through screen state plus launcher lifecycle, with duplicate suppression.
- Cancel a pending automatic launch when the user presses a remote key or the launcher loses focus.
- Unify home-shortcut and all-app context menus with one anchored layout, size, and visual style.
- Keep the complete context-menu panel narrower than its anchor app tile.
- Add subtle weather-dependent tinting to the home weather card.
- Add adaptive top and bottom text scrims for readable labels on light wallpapers.
- Unify menus, Settings, city selection, wallpaper selection, and boot-app selection around
  one low-saturation blue accent, focus outline, lift, shadow, radius, spacing, and type scale.
- Refresh the catalog immediately while the desktop is visible and after returning from another app.
- Add weather connection/read timeouts, resilient location parsing, Chinese condition translation,
  bounded responses, lifecycle cancellation, and immediate queued refresh.
- Scale Settings, Weather, Wallpaper, and app grids for 720p, 1080p, and 4K surfaces.
- Add focus descriptions and spoken focus updates for screen-reader users.
- Support long-press OK as an alternative to remotes without a Menu key.
- Add mouse-as-remote input: wheel or vertical drag for up/down, horizontal drag for
  left/right, left click for OK, right click for Back, and middle click for Menu.
- Make pointer clicks activate the card under the cursor across the launcher and settings pages.
- Keep every boot-app card inside the shared panel at five-column TV resolutions.

## Verification targets

- 0, 1, 20, 21, and 50 installed apps.
- TV-only (`LEANBACK_LAUNCHER`) applications.
- 720p, 1080p, and 4K landscape displays.
- Offline, slow, and recovered network states.
- Cold boot with boot launch enabled and disabled.
