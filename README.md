# CHEDU TV Launcher

A clean, ad-free glass home screen for Google TV and Android TV, with every setting on the remote.

It is built on [CleanYourTV](https://github.com/Gathin23/cleanyourtv) by Gathin23 and its contributors, which also
provides the safe TV clean-up this repository includes. The original project's page is kept in
[CLEANYOURTV.md](CLEANYOURTV.md).

## What you get

- **A dock where you want it:** bottom, top, left or right. Its lines of apps slide the way you press the remote.
- **Glass, your way:** one setting from clear to fully frosted, for the dock, buttons, menus and icons.
- **Icon styles:** Original, Tinted, Clear or Dark, at 4 to 8 apps per row.
- **A background that follows you:** the selected app's artwork, a slideshow of what it publishes (App preview), or your
  own wallpaper.
- **Quick menus:** Inputs, Connections (Wi-Fi, Ethernet, Bluetooth) and the TV's main settings pages.
- **Simple settings:** Apps, Dock, Appearance, Motion, and Home and system, with a live preview for most options.

## Screenshots

From a real TV, with some apps blurred for privacy.

| Frosted dock and Clear icons | Dock on the left |
|---|---|
| ![Home screen with a frosted glass dock at the bottom and colourless Clear icons](docs/images/chedu/home-clear-icons.jpg) | ![Home screen with the dock as a column on the left](docs/images/chedu/dock-left.jpg) |
| **Settings** | **Choosing a wallpaper** |
| ![Launcher settings menu: Apps, Dock, Appearance, Motion, Home and system](docs/images/chedu/settings.jpg) | ![Wheel of wallpapers with the selected one shown behind it](docs/images/chedu/wallpapers.jpg) |

## Using it

| Press | To |
|---|---|
| Left / Right | Move along the line of apps, and on to the next or previous line at its ends |
| Down / Up | Go on to the next line of apps, or back to the previous one |
| Hold Up, or Up on the first line | Reach Inputs, Connections, Settings and About |
| OK | Open the app |
| Hold OK | Move it, check for an update, uninstall it, or see its app info |

With the dock on the left or right, Up and Down move between apps, Right goes on to the next column and Left back to
the previous one.

Launcher settings are under **Settings**. Press **Save** or **Home** to keep your changes; **Back** asks first.

## Install it

You need a Google TV or Android TV (Android 8 or newer) and a computer on the same Wi-Fi. It does not work on Samsung,
LG, Roku or other TVs that don't run Android.

1. Download this repository.
2. Open it in a coding assistant such as Claude Code and say:
   *"Clean up my TV and install the launcher. My TV is a &lt;brand and model&gt; at &lt;IP address&gt;."*
3. The assistant follows [PROMPT.md](PROMPT.md): it backs up the TV, asks which apps you use, switches off only what
   you agree to, then builds and installs this launcher as the home screen.

Nothing is uninstalled by the clean-up, and it can be undone: see [docs/restore.md](docs/restore.md). Problems connecting
to the TV are covered in [docs/TROUBLESHOOTING.md](docs/TROUBLESHOOTING.md).

**When you finish, switch the TV's debugging off again.** While it is on, other devices on your network may be able to
connect to the TV.

This launcher has been tested on one TV: a Skyworth SW-22AE NF with Google TV 14. The dock's starting apps and the Live TV
app are set in `launcher/app/src/main/res/values/config.xml`; apps a TV doesn't have are skipped.

## Privacy and permissions

The original launcher never goes online. This one can, for one option that is off until you choose it:

| Permission | Why |
|---|---|
| Internet | **App preview** only: downloads the pictures apps publish, from those apps' servers |
| Read TV listings | **App preview** only: finds those pictures. Android asks you first |
| Request deleting packages | The **Uninstall** row; Android confirms before removing anything |

There are no ads, accounts or analytics in the launcher.

## Credit and licence

CHEDU TV Launcher is a modified version of CleanYourTV, under the same [MIT licence](LICENSE). Thanks to Gathin23 and
everyone who contributed to it. The TV lists, tools and clean-up guide come from that project; please don't report problems with
this launcher to them.
