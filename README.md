<img src="src/main/resources/icon.png" alt="" width="128" align="right">

# Create: Railways Unlimited

Addon for [Create](https://modrinth.com/mod/create) 6.0.10+ on Minecraft 1.21.1 (NeoForge) that adds:

- **Angled track:** straight train track at multiples of **5°, 15°, 30° or 45°** instead of only 0° and 45°.
- **Parallel track:** lay a second track next to an existing one with one click, turns and grades included.
- **Speed signs:** limit how fast trains go, always or by weather, time of day, kind of train or way at a switch.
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

### Parallel track

Hold **B** with track in hand and aim at a track: a click lays the same piece next to it on the aimed side, with
its turns and grade. Pieces laid one after another join into one track. The gap between the two tracks' edges is set
in the track settings (G), default 1 block (two standard tracks 4 blocks apart), and stays about the same next to
wide or narrow gauge; turns too tight for a parallel track on their inner side are refused. B only counts while
aiming at track with track in hand, so other mods can use the key elsewhere.

## Speed signs

1. **Link and place:** click a track with a speed sign, like with a signal, to pick the spot and the direction it is
   for, then place it within 16 blocks. On top of a block it stands on a post 1–10 blocks tall (look up along the
   post and click to pick the height) and faces the trains at the exact angle of the track; against the side of a
   block it hangs from it. Two signs for opposite directions can share one spot.
2. **Rules** (right-click): up to 4 rules "when [condition] → limit the speed to X km/h / cancel all limits", any
   whole km/h from 10 to 300 (one block is one metre). Conditions: always, rain, thunderstorm, day, night, passenger
   train (with seats), freight train (without), and to the branch at the first switch past the sign. A rule whose
   condition holds beats "always"; when no rule applies, the sign says nothing. Copy and Paste carry rules to other
   signs.
3. **On the sign:** a yellow board with the speed for each rule (a black stripe for "cancel"), and a plate with the
   condition under conditional ones.
4. **Lit look** (in the rules, "Look: Lit"): a black box with three digits of light dots instead of the boards. It
   lights up for the nearest train coming towards it within 64 blocks along the track (a server option), also one
   standing in a station before it, and shows the limit for that train ("---" for none); it blinks while the
   train is too fast and is dark without a train. Right-click it with a dye to change the colour (yellow at first).

- **Trains driven by a schedule** brake before a lower limit so they pass the sign at it. What a sign said as the
  train's front passed holds until its rear passes the next sign; stopping at a station ends all limits. Signs work
  in unloaded chunks.
- **A train driven by hand** brakes down to the limit, and its speed gauge is hatched from the limit on.
- **Timetables:** travel times and arrival estimates count with the signs (see below).
- **Line up with the track alongside:** hold **Left Alt** (rebindable) with a speed sign or a train signal and click
  a track: the spot goes level with the nearest sign or signal on a parallel track, even partway along an angled
  block; a blue line shows it first. A speed sign then also stands where its neighbour stands, moved over by the
  track spacing and with its post height picked in advance; a signal block is placed wherever you like.
- Who may change signs is set like for speakers. Recipe: an iron sheet over a stick makes two.

Hold **W** over the sign for a Ponder scene.

## Light signals

A head of three lamps, yellow, green and red from the top, showing a Create train signal with the Czech meaning of
yellow (red blinks while the signal is invalid; an unlinked head is dark). Only the look changes: trains still obey
Create's own signal, so a yellow head is still a green signal for them.

- **Red:** the train signal shows stop.
- **A train with a schedule coming:** by its way. The next signal on it shows stop: yellow (behind a chain signal:
  red, the train waits there). Else green.
- **A manual train or none** (the way is not known): over all the ways on to the next signals, like Create's chain
  signal. All free: green; only some showing stop: blinking yellow; all showing stop: yellow (red for a chain signal).
- Turning off into a branch has no aspect of its own: speed signs tell the speed for it.

1. **Link:** right-click a train signal with the light signal, like a speaker picks stations: the picked signal is
   outlined while you hold it, and sneak-clicking elsewhere forgets it.
2. **Place** within 32 blocks of it: on top of a block it stands on a post 1–10 blocks tall like a speed sign and
   faces the signal's trains at the exact angle of the track; against the side of a block it hangs from it; click
   the top of the linked signal again to put it right on the signal. Many heads can show one signal.
3. **With a speed sign:** click a speed sign with it to mount it on the sign: the upper half of the board puts it
   above the boards, the post or the lower half below them; on a sign hanging on a block it hangs under the
   boards. Put the sign up first. A speed sign (or another light signal) placed under a light signal hanging on a
   block hangs under it. Sneak + right-click the sign with an empty hand takes mounted light signals off.
4. **Same point on the track:** a speed sign and a light signal together are always for the same point. Click a light
   signal's post with a speed sign to put the sign on it (the upper half of the head puts the sign above it, else
   below), or click a light signal hanging on a block to hang the sign under it; no track click needed. Mounting a
   light signal on a speed sign moves the sign to the signal's point. A speed sign alone can take a train signal's
   point too: click the train signal instead of the track.
5. **Engineer's Goggles:** looking at a light signal outlines its train signal and that signal's point on the track;
   looking at a speed sign outlines its point on the track.

Recipe: an iron sheet and a nixie tube.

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
  "N seconds before a train arrives" counts over the stops before too: a train still waiting at an earlier stop
  is told in time, once it has run the trips on the way before.
- **Steps:** play a file, play the file named like a value (a list plays each item), pauses, variables, if / else
  if / else, for each, repeat, break, function calls and return. A pause with a negative length is an overlap: the
  next recording starts that long before the one before it ends, to skip silence at the end of a recording.
- **Saved with the world:** in single player, announcements still playing when the world is left go on when it is
  played again, and nothing already announced is announced twice.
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
- **Delays:** each trip between two schedule points is compared with a free run along its route, worked out as the
  train sets off: speeding up, slower through turns, keeping to the speed signs as they read in any weather and at
  any time (the kind of train and its way at switches count), braking to stop. A limit only for rain or night makes
  the train late. The delay adds up over the stops and resets at a time-of-day wait or a terminus. Announcements
  can tell it, and their arrival times count with the turns and signs too.

## Optional mod support

None of these is required.

- **Create Railways Navigator:** its delay forecasts, train lines and timetable times in announcements; trains
  with a terminus show it as their destination; speed signs are limits on the route for its travel times. Server options for a real-time clock and keeping "Dynamic Delay"
  delays; client options for times with seconds and both arrival and departure times.
- **Steam 'n' Rails:** preview by track type; passing triggers react to its "Waypoint through Station".
- **Create Track Map:** a server option shows a train's line, destination and delay colour on the web map.
- **Speed signs on Create Track Map:** the web map draws speed signs as small icons beside the track (a server
  option, on by default); hovering one tells what it says to each kind of train now and lists its rules.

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
