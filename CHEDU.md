# CHEDU TV Launcher

A clear glass take on the CleanYourTV launcher for Google TV / Android TV, kept on the
`kigochedu-glass-launcher` branch of this fork. Everything else (the TV clean-up guide, tools and the
tested TV lists) is the original [CleanYourTV](https://github.com/Gathin23/cleanyourtv) project, MIT licence.

## What is different

- **Fixed dock:** one line of apps that follows the remote: Up slides it up to the next line, Down slides it back, and
  Left / Right carry on to the next or previous line at its ends. Up on the last line, or held, goes to the buttons.
- **App backdrop:** the selected app's own artwork fills the screen above the row, unblurred, for every app.
  Or a **custom wallpaper**: the TV's wallpaper collection, a picture on the TV (Downloads, USB), or one found on
  Google Images / Google Drive in the TV's browser.
- **App preview** (off unless chosen): the pictures the selected app publishes, as a slideshow. This is the only thing that
  goes online: each picture comes from the app's own servers. Apps that publish none show their artwork, slowly moving.
- **Clear glass look:** smaller round glass buttons, a glass dock band and clear glass dropdowns.
- **Icon styles:** Original (each app's artwork), Tinted, Clear and Dark, chosen on the TV.
- **Header:** the clock in the corner, with the greeting and the date beside it.
- **Connections** button: Wi-Fi (with the network name), Ethernet and Bluetooth.
- **Settings** button: the TV settings' main pages (Network, Accounts, Apps, Display & Sound, Remotes,
  Privacy, Accessibility, System) and Launcher settings.
- **Dock location:** bottom, top, left or right.
- **Hold OK on an app:** Uninstall (apps you installed) and Check for update (opens the app's Play Store page).
- **Glass:** from clear to fully frosted, on the dock, buttons, menus, settings and Clear icons.
- **Launcher settings:** Apps, Dock, Appearance, Motion, and Home and system. Each opens its options, and each option
  fills the screen with its live preview. **Save** or the Home button keeps the changes; Back asks.

## Install it on a TV

1. Download this repository and switch to the `kigochedu-glass-launcher` branch.
2. Open it in a coding assistant (Claude Code or similar) on a computer on the same Wi-Fi as the TV, and say:
   *"Clean up my TV and install the launcher. My TV is a &lt;brand and model&gt; at &lt;IP address&gt;."*
3. The assistant follows [PROMPT.md](PROMPT.md): it backs up the TV, asks which apps you use, switches off
   only the rest, then builds and installs this launcher as the home screen.

Everything can be undone; see [docs/restore.md](docs/restore.md). Defaults for the dock and other launcher
choices are in `launcher/app/src/main/res/values/config.xml`.
