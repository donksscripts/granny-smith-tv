![Granny Smith TV](res/drawable-xhdpi/banner.png)

# Granny Smith TV

A calm home screen for Google TV: one big picture of what you were last watching, and your apps underneath. No adverts, no promoted rows.

- **Your shows first.** It opens on the last thing you watched. OK resumes it, left and right go through the rest.
- **It follows the app you are on.** Move to an app and the picture changes to what you were watching there.
- **Big, plain app grid.** Five to a row, the first five in a dock. The top stays put while the apps scroll.
- **Light.** About 1,000 lines of plain Java, no libraries. Made on a TV with 2.4 GB of memory and a slow processor.
- **Reversible.** The TV's own home screen stays installed; one command puts it back.

## Will it work on my TV?

It has been used on **one TV**, a Hisense Google TV on Android 12, and tested on Google's Android 14 TV emulator with made-up shows. It needs Android 12 or newer and a TV whose own home screen is Google TV (`com.google.android.apps.tv.launcherx`). On anything else, expect to change `HomeWatch.java`.

Shows appear only for apps that report what you watch to the TV's own *Continue watching* list. Some never do. For those it shows the row the app publishes for home screens, if it has one.

## Build

You need JDK 17 and the Android SDK command-line tools with `platforms;android-34` and `build-tools;34.0.0`.

```bash
ANDROID_HOME=~/Library/Android/sdk ./build.sh
```

The first build makes your own signing key (`key.p12` and `key.pass`). Keep both: updates must be signed with the same key. They are in `.gitignore`; never publish them.

## Install

Turn on developer options and USB or network debugging on the TV, then:

```bash
./install.sh 192.168.1.50
```

Accept the prompt on the TV. Turn debugging off again when you are done.

To take it off: `./uninstall.sh 192.168.1.50`

## Make it yours

`res/values/config.xml` holds the apps that come first, in order, and the apps whose pictures already have the show's name in them.

## What it can see

- **What you watched** (`READ_TV_LISTINGS`): read on the TV to draw the screen. It is not sent anywhere.
- **The internet**: only to fetch the pictures the apps link to. Whoever hosts a picture sees that request, as with any home screen that shows it. No accounts, no analytics. The optional Stan reader also looks names up, see below.
- **An accessibility service** (`HomeWatch`): told which screen just opened, so it can open this one when the TV's own home appears. It does not ask for the contents of screens and never takes key presses.

Sideloading an accessibility service is a real grant of trust. Read `HomeWatch.java`; it is under 70 lines.

## Optional: Stan

Stan does not report what you watch. `StanWatch` can read the show's name off Stan's own pages instead. **It is off unless you turn it on:**

```bash
./stan.sh 192.168.1.50 on      # or off
```

It is limited to Stan and never reads another app. It keeps the show's name and episode on the TV, and sends the name and year to TVmaze (series) or Wikipedia (films) to find a picture. It misses shows started from Stan's front page, and a redesign of Stan's pages can break it.

## Adding another app

If an app does not report what you watch, write a small service like `StanWatch.java` for it: limit it to that one app, leave it off by default, and when something is played call

```java
Kept.add(context, packageName, title, "S1 E2", year, isSeries);
```

That stores the show, finds a picture and puts it on the screen. If the app starts reporting its own shows, those win.

## Known limits

- The TV's own home screen can flash up for a moment, since it stays switched on for the Google Assistant.
- The Inputs button only appears on TVs with the same maker's inputs screen as ours.

## Licence

MIT, see `LICENSE`. The code is original. App names, logos and show pictures belong to their owners and are loaded from the TV and its apps; none are included here. The lettering in the banner is set in [Outfit](https://github.com/Outfitio/Outfit-Fonts) (SIL Open Font License). Series data and pictures for the Stan reader come from [TVmaze](https://www.tvmaze.com) (CC BY-SA), film pictures from Wikipedia. This project is not connected with any of them.
