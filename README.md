# Granny Smith TV

**Turn on the TV and carry on watching.** A calm home screen for Google TV: one big picture of what you were last watching, and your apps underneath. No adverts, no promoted rows.

![The home screen: a full-screen picture of the film you were last watching, a Resume button, and two rows of apps](docs/home.jpg)

| | |
|---|---|
| ![Cosmos Laundromat filling the screen](docs/shows.jpg) | ![Caminandes filling the screen](docs/shows-2.jpg) |
| **Left and right go through what you were watching.** | **OK picks up where you stopped.** |
| ![Paramount+ selected, with Big Buck Bunny behind it](docs/follows-the-app.jpg) | ![The app grid scrolled down, with the film still on top](docs/all-apps.jpg) |
| **Move to an app and see what you were watching there.** | **Scroll the apps and your show stays put.** |

<sub>Real screenshots of the app on Google's Android 14 TV emulator. The app tiles are examples, and the films are free ones ([credits](#picture-credits)) standing in for whatever you were watching; they may not be on the services shown. App names and logos belong to their owners. This project is not connected with, or endorsed by, any of them.</sub>

- **Your shows first.** It opens on the last thing you watched. OK resumes it, left and right go through the rest.
- **It follows the app you are on.** Move to an app and the picture changes to what you were watching there.
- **Big, plain app grid.** Five to a row, the first five in a dock. The top stays put while the apps scroll.
- **Light.** About 1,000 lines of plain Java, no libraries. Made on a TV with 2.4 GB of memory and a slow processor.
- **Reversible.** The TV's own home screen stays installed; one command puts it back.

## Will it work on my TV?

It has been used on **one TV**, a Google TV on Android 12, and tested on Google's Android 14 TV emulator with made-up shows. It needs Android 12 or newer and a TV whose own home screen is Google TV (`com.google.android.apps.tv.launcherx`). On anything else, expect to change `HomeWatch.java`.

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
- The Inputs button only appears on TVs that let other apps open their inputs screen.

## Licence

MIT, see `LICENSE`. The code is original. App names, logos and show pictures belong to their owners. The app loads them from the TV and its apps and includes none itself; the screenshots in `docs/` show some as examples. The lettering in the app's icon is set in [Outfit](https://github.com/Outfitio/Outfit-Fonts) (SIL Open Font License). Series data and pictures for the Stan reader come from [TVmaze](https://www.tvmaze.com) (CC BY-SA), film pictures from Wikipedia. This project is not connected with any of them.

### Picture credits

The screenshots in `docs/` show pictures from these films, cropped and darkened by the app. They keep their own licences, and neither they nor the app logos are covered by the MIT licence.

- [Spring](https://commons.wikimedia.org/wiki/File:Blender_Open_Movie_-_Spring_(2019).png), © Blender Foundation, [CC BY 4.0](https://creativecommons.org/licenses/by/4.0/)
- [Cosmos Laundromat](https://commons.wikimedia.org/wiki/File:Tornado_deevad_01.jpg), © Blender Foundation, [CC BY 3.0](https://creativecommons.org/licenses/by/3.0/)
- [Caminandes: Gran Dillama](https://commons.wikimedia.org/wiki/File:Caminandes_gran_dillama.png), Francesco Siddi and Pablo Vazquez, [CC BY 3.0](https://creativecommons.org/licenses/by/3.0/)
- [Big Buck Bunny](https://commons.wikimedia.org/wiki/File:Big_Buck_Bunny_thumbnail_vlc.png), © Blender Foundation, [CC BY 3.0](https://creativecommons.org/licenses/by/3.0/)
