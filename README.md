<img src="src/main/resources/icon.png" alt="" width="128" align="right">

# Create: Railways Unlimited

Addon for [Create](https://modrinth.com/mod/create) 6.0.10+ on Minecraft 1.21.1 (NeoForge) that adds:

- **Angled track:** straight train track at multiples of **5°, 15°, 30° or 45°** instead of only 0° and 45°.
- **Speakers:** station and train announcements put together from your own recordings, with an editor that works
  like simple code.

## Angled track

- **Settings:** wear Engineer's Goggles, hold track and press **G** (rebindable in Controls). Settings are stored per
  player and per world:
  - angle step (5° / 15° / 30° / 45°, default 45°) and maximum segment length (32–512 blocks);
  - preview by track type (only with Steam 'n' Rails: wide / narrow gauge, monorail);
  - debug: show joints, remove "ghost" track graph nodes around you.
- **Place track like in Create:** click an existing track, then click where the new track should end. The end
  direction follows where you look, snapped to the chosen step.
- **Keys while connecting track** (shown under the hotbar, the active one lights up):
  - **Left Control:** widest possible turn (without it: the smallest one, like Create);
  - **Left Alt:** straight track, ending at the aimed block's height (aiming into the air: the start's height);
  - **Y:** keep the height; **X:** keep the grade the previous piece was built with (only one of the two at a time).
- **Goggle overlay:** while wearing goggles and holding track, the angle, step and grade of the track about to be
  placed are shown next to the crosshair.

## Speakers

### Getting started

1. **Sounds:** put your recordings (`.ogg`, `.wav` or `.mp3`, subfolders allowed) into
   `config/railways_unlimited/sounds` of the server (in singleplayer: of your game folder) and run
   `/railways_unlimited sounds reload`. Players download them when they join. The folder has a `README.txt`.
2. **Craft a speaker:** Redstone Link on top, Electron Tube – Note Block – Electron Tube in the middle, Railway Casing
   below (makes two).
3. **Link stations:** with the speaker in hand, click the station blocks it should announce for (like a Mechanical
   Arm's targets), then place it anywhere nearby. Speakers linked to the same stations form a group: they share
   their announcements and each player hears an announcement once, from anywhere in range of the group.
4. **Open it** (right-click): set its range and the platform of each station; the circle button shows on the
   ground where the group is heard. **Announcements** opens the editor.

Hold **W** over a speaker for Ponder scenes: linking and range, and a walk through the announcement editor.

Speakers placed on a train before it is assembled become the train's speakers: click them on the assembled train
to edit. All speakers of a train share its announcements, and the sound travels with the carriages.

### Announcements

An announcement is a **trigger**, optional **conditions** and **steps**, shown like code, for example:

```
Train approaching the station (30 s)
▶ gong.ogg
⏸ Medium pause
▶ stations/ + [next station]
if [delay min] > 0:
    ▶ delay/late.ogg
    ▶ numbers/ + [delay min]
end
```

- **Triggers** at stations: a train approaching this platform, departure coming close, a train late by each
  further N seconds, a train passing through. On trains: approaching the next stop, departure coming close, after
  departing, passing a station, running late. "Every N seconds" plays anywhere.
- **Steps:** play a file, play the file named like a value (a list plays each item), pauses, variables, if / else
  if / else, for each, repeat, break, function calls and return.
- **Values:** texts, numbers and lists; game values such as the station, platform, train, destination, next
  station and delay, each with a description and an example.
- **Functions:** built-in ones split texts, work with lists, do arithmetic and turn numbers into digits or place
  values, so announcements work in any language. Shared functions (with parameters, optional ones with a default,
  and a return value) are made by operators and used by everyone; "Usages" shows where each is called.
- **Jingles:** an intro, a separator and an outro around queued announcements.
- **Try** plays an announcement right away and shows a trace of what ran.
- Steps, announcements and functions copy and paste as text (Ctrl+C / Ctrl+V), also between worlds and servers.
- **Sound volumes:** "Sounds…" lists the library by folder with a volume per file (0-400 %) and a preview; "Even
  out" measures recordings and sets them as loud as the typical one, without distorting.

### For server owners

- By default anyone may change speakers. On a public server set `editing = "ADMINS"` in
  `railways_unlimited-server.toml`, otherwise any player can change the announcements of any station.
- Shared functions and sound volumes can only be changed by operators. Volumes are kept in `volumes.json` in the
  sounds folder, so they travel with the files.
- The server config also limits the speaker range, the station distance and the size of the sound library.
- Operators can change the server config in game: from the mod's config screen (Mods > Create: Railways Unlimited >
  Config) or with `/railways_unlimited options`. Changes apply at once and reach all players.

## Trains and delays

- **"Terminus" instruction** for train schedules: marks the end stations of a line, so announcements (and Create
  Railways Navigator) know a train's destination: the next terminus.
- **Delays:** each trip between two schedule points is compared with a free run along its route (speeding up,
  slowing for turns and for speed signs that apply in any weather, braking to stop); the delay adds up over the
  stops and resets at a time-of-day wait or a terminus. Announcements can tell it.

## Optional mod support

None of these is required.

- **Create Railways Navigator:** its delay forecasts, train lines and timetable times in announcements; trains
  with a terminus show it as their destination. Server options for a real-time clock and keeping "Dynamic Delay"
  delays; client options for times with seconds and both arrival and departure times.
- **Steam 'n' Rails:** preview by track type; passing triggers react to its "Waypoint through Station".
- **Create Track Map:** a server option shows a train's line, destination and delay colour on the web map.

## How it works

Angled pieces are ordinary Create curves (`BezierConnection`) between invisible *anchor* blocks that use Create's own
track block entity. That keeps stations, signals, train navigation and map mods such as Create Track Map working
without gaps. Straight curves do not slow trains down like real curves do.

Slopes behave like Create's: a free end lies flat, continuing from it tilts the joint so the hill runs on, level
track after a hill leaves the hill as it is, and a Create track block between two slopes is tilted to their average.

Announcements are plain data that the server runs step by step with limits on steps, nesting, loops and list sizes,
so an announcement always ends. Sound files are cached by players under their hash.

## Limitations

- Trains can stop at stations on angled track, but are assembled on 0°/45° track as in Create.
- Girders and paving from the off-hand are not applied to angled pieces yet.
- Angled track cannot connect to Create's steep ramp track (the 1:1 slope blocks); Create's own smooth slopes work fine.
- Many speakers at once (a large server) have not been load-tested yet.

## Development

`.\dev.ps1` starts the dev client, `.\dev.ps1 runGameTestServer` runs the automated in-game tests,
`.\dev.ps1 build` builds the jar into `build\libs`. Dev runs also load Create Track Map (web map at
http://localhost:3876), Steam 'n' Rails and Create Railways Navigator; none of them is a dependency of the mod.

Multiplayer on one machine: `.\dev.ps1 runServer` starts a dedicated server in `run-server` (set `online-mode=false`
there and accept the EULA), `.\dev.ps1 runClient2` a second client as `Tester2` in `run-client2`; both clients join
`localhost`. The game tests use their own folder, `run-gametest`, so they can run while the game is open.

### Releasing

GitHub Actions builds the jar and runs the game tests on every push. To release: set `mod_version` in
`gradle.properties`, add a section for it to `CHANGELOG.md`, commit, then push a matching tag
(`git tag -a v<version> -m <version>` and `git push origin v<version>`). The workflow creates the GitHub Release with
the jar and that changelog section (versions with `alpha` or `beta` are marked as pre-releases) and uploads the jar to
CurseForge (project 1819444) when the `CURSEFORGE_TOKEN` repository secret is set.
