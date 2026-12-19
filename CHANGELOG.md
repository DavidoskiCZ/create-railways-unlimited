# Changelog

All notable changes to this mod. Each release on GitHub takes its notes from the section of its version.

## [Unreleased]

## [0.3.0-beta.2] - 2026-12-19

### Added
- Light signal: a head of three lamps (yellow, green, red from the top) showing what a Create train signal shows,
  red blinking while the signal is invalid. Right-click a train signal with it to link it, then place it within 32
  blocks: on a post 1–10 blocks tall like a speed sign (facing the signal's trains at the exact angle of the
  track), hanging on the side of a block, or on top of the signal itself (click its top again). Click a speed
  sign with it to mount it on the sign: the upper half of the board puts it above, the post or the lower half
  below, and under a sign hanging on a block. A speed sign or light signal placed under one hanging on a block
  hangs under it. Sneak + right-click the sign with an empty hand takes mounted light signals off. Recipe: an iron
  sheet and a nixie tube.
- Light signals show yellow the Czech way, only as a look (for Create's trains it stays green): yellow when the
  next signal on the coming train's way shows stop, red behind a chain signal whose exit on its way is taken.
  A train with a schedule is read as soon as it enters the section before the signal (no other train can get
  between them then), its way followed through every switch to the next signal. Without a known way (a manual train or none), all the ways on count: blinking yellow when only some of them end
  at a signal showing stop.
- Light signals link like speakers to stations: the train signal picked with a light signal in hand is outlined,
  sneak-clicking elsewhere forgets it, a picked signal that was broken is forgotten, and linking follows the speaker
  permissions.
- A speed sign and a light signal together are for the same point on the track: click a light signal's post with a
  speed sign to put the sign on it (above the head on its upper half, else below), or click a light signal hanging on
  a block to hang the sign under it; the sign takes the point of the light signal's train signal, no track click
  needed. Mounting a light signal on a speed sign moves the sign to its signal's point. A speed sign can also take
  a train signal's point by clicking the train signal instead of the track.
- A light signal keeps its height when a speed sign is added to it: a sign below the head goes under it, one above
  makes the post a block taller (on a post at the 10-block limit the head goes a block down). A head mounted above
  a speed sign likewise makes the post a block taller, so the boards stay, and taking it off makes it shorter
  again. Mounted heads keep their hitbox, as on a post of their own.
- With Engineer's Goggles, looking at a light signal outlines the train signal it shows and that signal's point on
  the track; looking at a speed sign outlines its point on the track.
- Light signals and speed signs come in three sizes: click one with a wrench for large, small and back to
  normal (on a post, on a wall or on a signal gantry; hung on a gantry they start large; shown in their
  Ponder scenes). The wrench no longer turns them: they always face the
  trains on their track.
- Signal gantry: a steel bridge over parallel tracks for signals. Click the two outer tracks with the Signal Gantry
  item (straight or curved, also tracks laid by hand at the same angle) and it shows in the world; Ctrl + mouse
  wheel sets its height, Shift + mouse wheel how far its columns stand from the tracks. Its width, height, style and
  what it costs show above the hotbar. Click again to build it: a lattice girder with a
  walkway and railings, a lattice column at each end down to the ground (each to its own, so it stands on a slope)
  with a ladder to climb up. A speed sign or light signal standing in its way moves onto the gantry over its
  own track, with its rules and a light on it (dropped if its track does not pass under the gantry). Breaking
  any part takes the whole gantry down and gives back what was paid for it (dropped; sneaking with a wrench puts it
  into the inventory instead).
- Signal gantry styles, picked with Alt + mouse wheel while placing it (the last one is remembered): steel like
  Create's metal girders (metal girders and iron sheets), dark steel (the same), wood (any logs and planks), brass
  (brass sheets) and copper (copper sheets).
- Light signals and speed signs on a signal gantry: click the gantry with one and it hangs on the side of the
  gantry over its own track (a light signal over the track of its Create signal, a speed sign over the track it was
  linked to, found by following the tracks), on the side its trains come from, so both sides can carry one for each
  direction. It sits at the level of the walkway on a thin upright bolted to the girder and the railing, turned
  exactly with the gantry also when it crosses the tracks at an angle. A speed sign and a light signal over the same
  track hang on one upright: the new one goes above the other when the walkway is clicked, below it when the girder
  is, and the whole stack moves up so nothing hangs below the girder. Taking the gantry down takes them down with it
  and gives them back too. A speed sign with no track picked hangs over the track nearest to where the gantry was
  clicked, facing the side it was clicked from.
- The signal gantry's girder is half a block deep, and it can be clicked.
- Things hung on a signal gantry hang only on its upright, with no post of their own; the gantry's ladders end at the
  walkway; a wooden gantry's columns, girder chords and uprights are spruce logs with their bark.
- Lit speed signs: in a speed sign's rules, "Look: Lit" turns it into a black box with three digits of light dots,
  for tunnels and metros. It lights up only for the nearest train coming towards it within 64 blocks along the
  track (a server option), also one standing in a station before it, and shows the limit for that train (by its
  kind, the weather, the time and its way at the switch), "---" for no limit. It blinks while the train is faster
  than the limit and is dark without a train. Yellow at first; right-click it with any dye to change the colour
  (uses up the dye). Works on a post and hanging from a block; trains keep to it as to any sign.
- Lining up speed signs and train signals with the track alongside: hold Left Alt (rebindable) with a speed sign
  or a signal and click a track, and the spot goes level with the nearest sign or signal on a parallel track, also
  partway along angled track. A blue line shows it while the key is held. A speed sign is then put up like its
  neighbour (same distance and side from the track, the same post height picked in advance, you confirm it); a
  signal block is placed anywhere as usual.
- Speed signs on Create Track Map's web map: small icons beside the track on the side the sign stands, showing its
  first two boards like in the world ("+N" for more rules), a small square when zoomed out. Hovering one tells
  what it says now to passenger and freight trains, straight on and into a branch (by the weather and time of
  day), and lists all its rules, in Czech or English by the browser. It has its own layer to switch it off, and a
  server option ("Track Map: speed signs", on by default). Signs come with the map's signals and show up or go away
  as fast; one at a signal's point is drawn under the signal's icon. Every board is drawn full size.
- A speed sign at the point of a train signal draws no arrow in the track: the signal's arrow is there (also the
  two-way one of two signals on one block), not both over each other.
- Light signals, speed signs and Steam 'n' Rails' semaphore arms are drawn as far as the render distance, not
  only within a few chunks.
- New item icons for the speed sign (a "40" board with shading) and the light signal (a head with hoods and a lit
  green lamp on a post bending over to it).
- Ponder scenes (hold W over the item): the light signal (linking, post and wall, what each aspect means), the
  light signal with a speed sign on one post or hanging under each other (also shown for the speed sign), and the
  signal gantry (picking tracks, preview keys, styles, signals on it, taking it down).
- A train signal is invalid when the track behind it leads over crossings of angled tracks (or any track curves)
  round to its front, as Create already does where straight track blocks cross.
- Pick block (the middle mouse button) on an angled track or any other track curve picks its track.
- Overlap in speaker announcements: a custom pause with a negative length (down to -10000 ms) starts the next
  recording that long before the one before it ends, and both play at once for that time. It skips silence at the
  end of a recording that would make the announcement slow. The step list shows it as "⏩ Overlap 300 ms". Pauses
  in a row add up (500 and -200 make a 300 ms gap), also across the end of an announcement into the jingles around
  it; the next recording never starts before the one before it did.
- Speaker announcements going on when a single player world is left (or saved by autosave) are kept with it and go
  on when it is played again: the recording that was playing plays again from its start, then the rest of the
  queue with its jingles. Announcements tried in the editor are not kept; speakers on trains are found again on
  their train.

### Changed

- Light signals look like Czech ones: a narrow black head with a rounded top and a hood over each lamp; on its own
  post the head is beside the mast, held by brackets under a bent arm. Speed sign numbers are bolder, and the lit
  sign has a bezel and a visor.

### Fixed
- Marks of signals and speed signs on curved track are drawn exactly where trains take them; Create draws them
  up to a quarter of a block off along the curve, so marks lined up across parallel curves did not look lined up.
- Pauses between recordings in speaker announcements were about 0.1-0.15 s longer than set, and recordings without
  a pause had such a gap too: the next recording now starts right at the end of the one before (counted from its
  length).
- In a paused single player game, speaker announcements went on: the playing recording paused, but the next ones
  still started. Now the whole queue waits and goes on where it stopped when the game does.
- "Train approaching the station" and "train passing" set in seconds were told only once the train set off for
  this station, too late when the trip from the stop before is shorter than the time set. They now count the trains
  still coming from further away too, waiting at an earlier stop or travelling to it: what is left of their wait or
  trip, then each stop's wait (when it waits for time) and trip on the way, as the train ran that trip at best
  before. A trip the train has never run yet (or a wait for cargo, redstone and such) is still told when the train
  sets off. The trips are kept in the world.
- Loading a world again, a speaker announced once more what it had already announced (a train still coming):
  speakers at stations and on trains now keep what they have announced with the world.

## [0.3.0-beta.1] - 2026-12-13

Parallel track and speed signs, with travel times in the timetable that follow the signs.

### Added
- Parallel track: hold **B** with track in hand and aim at a track; a click lays the same piece next to it, on the
  aimed side, keeping its turns and grade. Pieces laid one after another join into one track. The gap between the
  two tracks' edges is set in the track settings (G), default 1 block (two standard tracks 4 blocks apart), and
  stays about the same next to wide or narrow gauge; the distance between the middles is whole blocks, the same on
  straights and in turns. Turns too tight for a parallel track on their inner side are refused.
  B only counts while aiming at track with track in hand, so other mods can use it elsewhere.
- Speed signs (Czech "rychlostník"): link one to a track like a signal, then place it on top of a block, on a post
  1 to 10 blocks tall (picked by looking up along it after placing, changed from its editor later), or against the
  side of a block. A sign on a post faces the trains at the exact angle of the track.
  - Its editor holds up to 4 rules "when [condition] → limit the speed to X km/h / cancel all limits" (any whole
    km/h from 10 to 300, one block is one metre). Conditions: always, rain, thunderstorm, day, night, passenger
    train (with seats), freight train (without), and to the branch at the first switch past the sign. A rule whose
    condition holds beats "always"; when no rule applies the sign says nothing to the train. The editor copies a
    sign's rules and pastes them into others.
  - The sign shows a yellow board for each rule with the speed (a black stripe for no limit) and a plate with the
    condition under it.
  - Trains driven by a schedule brake before a lower limit so they pass the sign at it; a train driven by hand
    brakes down to the limit, and its speed gauge is hatched from the limit on, like from the throttle. What a sign
    said as the train's front passed holds until its rear passes the next sign, and stopping at a station ends all
    limits. Signs work in unloaded chunks.
  - Signs apply to one direction; like signals, two signs for opposite directions can share one spot of track.
  - Who may change them is set like for speakers. Recipe: an iron sheet over a stick makes two. A Ponder scene
    (hold W over the item) shows how to place and set them.

### Changed
- Train delays and arrival times follow the route: the plan of a trip between two schedule points is a free run
  along it worked out as the train sets off (speeding up, slower through turns, keeping to the speed signs that
  say the same in any weather and at any time, which takes in the kind of train and its way at switches, braking
  to stop), no longer the trip's fastest run so far, so a new or changed sign counts from the next trip on. A limit
  that holds only in rain, at night and the like makes the train late. Announcement times before an arrival or a
  run through a waypoint count with the turns and with the signs as they read for that train. Without Create
  Railways Navigator, a delay collected before this version stays until the next terminus or time-of-day wait.
- With Create Railways Navigator, speed signs are limits on the route for it too, so its travel times and real-time
  forecasts count with them.

### Fixed
- The sound of placing angled track plays at the player, not at the clicked end, which could be out of hearing.

## [0.2.0] - 2026-12-12

The first full release: speakers tested in multiplayer, Ponder scenes, sound volumes, operators changing server
settings in game, and versioned world data and network messages so later updates can keep worlds working.

### Added
- Operators can change the mod's server settings on a server (or in a world open to LAN) from the mod's config
  screen, where NeoForge's screen cannot edit them, or with `/railways_unlimited options`. Changes apply at once
  and reach all players.
- Ponder scenes for the Speaker (hold W over it): linking it to stations, its range, groups and sounds; and a
  walk through the announcement editor, from a new announcement to steps, values, conditions, trying, saving,
  copying steps, shared and built-in functions and jingles.
- With no sounds yet, the sound browser says where the files go: in single player with the folder's path and
  buttons to open the folder and to reload it (telling what it found or left out), on a server that an admin puts
  them in the server's folder.
- Volume of each sound file: "Sounds…" in a speaker's announcements opens the library by folder, with a volume
  slider (0-400 %) and a preview per file, and "Even out" (one file or all), which measures the recordings and sets
  them as loud as the typical one without distorting. Operators save it for the whole server; it is kept in
  `volumes.json` in the sounds folder.

### Changed
- The mod's world data (speakers, speaker groups, shared functions, train delays, track settings) is saved with a
  version, so later versions can convert it; data saved by a newer version of the mod is read as well as possible,
  with a warning in the log.
- Players with a different version of the mod's network messages than the server cannot join it, and are told
  which mod does not match, instead of running into errors in game. 0.2.0 needs players to update from the betas.
- Less work for the server with many speakers: the time until a train arrives or passes is worked out once per
  train and step instead of again for every speaker, and speakers remember which group they belong to.
- Ponder is listed as a dependency of its own (1.0.82 or newer, as Create needs), since the mod's Ponder scenes use it.

### Fixed
- A speaker loaded from damaged data keeps its range within the allowed limits instead of taking any number. Tests
  now feed damaged data to everything the mod saves and check that nothing breaks.

## [0.2.0-beta.1] - 2026-12-09

Speakers: station and train announcements put together from your own recordings, with an editor that works like
simple code.

### Added

#### Speakers
- **Speaker block** (crafted from a Redstone Link, two Electron Tubes, a Note Block and Railway Casing; makes two).
  Pick stations with it in hand like a Mechanical Arm's targets, then place it on any side of a block. Its screen
  sets how far it is heard, the platform of each station, highlights a station through walls, copies settings to
  other speakers and shows where the group is heard (bands on the ground). Broken stations unlink by themselves.
- Speakers linked to the same stations form a group that shares its announcements; speakers on an assembled train
  share the train's. Each player hears an announcement once, the same in both ears anywhere in range of the
  group's speakers (full volume up to 60 % of the range, fading out beyond), so more speakers widen the area.
- **Triggers** at stations: a train approaching this platform (seconds or blocks before), the departure of a
  standing train coming close, a train late by each further N seconds, a train passing through. On trains:
  approaching the next stop, departure coming close, some time or distance after departing, passing a station,
  running late. "Every N seconds" plays for any speaker, anywhere. Matching announcements queue one after another.
- **Jingles** per group or train: an intro before the first announcement, a separator between queued ones and an
  outro after the last.
- **Shared sound library:** `.ogg`, `.wav` and `.mp3` files (with subfolders) in `config/railways_unlimited/sounds`
  on the server are sent to players when they join and can be browsed and previewed in game;
  `/railways_unlimited sounds reload` picks up changes. MP3 decoding uses JavaMP3 (MIT).
- Announcements not meant for you are turned down (20 % by default): on a train everything but its own, elsewhere
  trains' and those of farther stations playing at the same time.
- Client options: speaker volume (up to 250 %), volume of others' announcements, hearing from the speakers'
  direction, and the sound cache size (512 MB by default per server; files unused for 30 days are deleted).
- Server options: who may change speakers (anyone, or only operators), largest range, how far stations may be,
  pause lengths, and size limits of the sound library.

#### Announcement editor
- Announcements are a trigger, optional conditions and steps, shown like code (indented blocks with "else if",
  "else" and "end"): play a file, play the file named like a value (e.g. `stations/[next station].ogg`; a list
  plays each item), pauses, variables, if / else if / else with "all" or "any" conditions, for each, repeat N
  times, break, function calls and return.
- Values are texts, numbers and lists; game values (station, platform, train, destination, next station, delay,
  ...) come with a description and an example. Built-in functions split and join texts, work with lists, do
  arithmetic and turn numbers into digits, place values or h/min/s, so announcements work in any language.
- **Shared functions** with parameters (text, number, list; optional ones with a default, shown as
  `name = default`), a description and a return value; on servers only operators change them. Renaming a function
  keeps its calls; moving or removing parameters asks first and lists the calls affected. "Usages" shows where a
  function is called and copies the list to the clipboard or writes it on an empty Create Clipboard. Broken calls
  show in red with ⚠.
- "Try" plays an announcement (with its jingles) and shows a trace of what ran: branches, loop rounds, values,
  files played or missing, warnings.
- Each announcement, jingle and function is saved on its own; several players can edit at once and see each
  other's changes, and saving over someone else's change asks first.
- Steps, whole announcements and functions copy and paste as text (Ctrl+C / Ctrl+X / Ctrl+V, shift+click selects
  several steps), also between worlds and servers.
- Limits on steps, nesting, loops and list sizes, so an announcement always ends.

#### Trains and delays
- **"Terminus" instruction** for train schedules: marks the end stations of a line, so a train's destination is
  the next terminus (in a terminus already the way back; an option sets when). Without it the destination is the
  schedule title, else the last station.
- **Train delays:** each trip between two schedule points is compared with its cleanest run; the delay adds up
  over the stops and resets at a time-of-day wait or a terminus. Values [delay min] / [delay s]. A delay is
  announced only when it is bigger than any told before for that stop or trip.
- Passing triggers react to waypoints ("travel to" without waits, e.g. Steam 'n' Rails' "Waypoint through
  Station") and are offered only with Steam 'n' Rails installed.

#### Optional mod support
- **Create Railways Navigator:** announcements take its delay forecasts, and the values [line], [category],
  [arrival h/min/s] and [departure h/min/s]. Trains with a terminus show the next terminus as their destination
  on its boards and displays. Server options: a real-time clock that no longer jumps when players sleep or
  /time set is used, and keeping a "Dynamic Delay" train's delay until it has caught up. Client options: times
  with seconds, and both arrival and departure times where it shows only one. Smaller fixes to its boards: a late
  train's real time under the scheduled one, "Train terminates here" in the train's row only.
- **Create Track Map:** a server option shows a train's line and destination when hovering it on the web map
  and colours trains by their delay (orange from 60 s, red from 300 s, adjustable).

### Fixed
- Turning while clicking with track (e.g. from 175° to 180°) could leave the track only flickering and anchors
  behind with no track.
- With Create Railways Navigator, a late train kept its delay only until the world was loaded again.

## [0.1.0-beta.3] - 2026-12-04

Tested in multiplayer on a dedicated server with two players without problems: each player keeps their own
settings (also after reconnecting and a server restart), previews are only shown to the player placing track, and
placing, joining and breaking angled track and running trains on it work for everyone.

### Fixed
- Schematicannon built angled track for free; it now needs the same tracks as placing it by hand.
- Track built towards the free end of a slope now tilts that end too, so the hill runs on without a flat spot.

### Changed
- The mod jar no longer contains the automated tests (smaller download).

## [0.1.0-beta.2] - 2026-11-08

### Added
- Mod icon.
- The mod list links to the GitHub page and the issue tracker.

### Changed
- Requires NeoForge 21.1.219 or newer (was 21.1.265), so the mod also runs in older 1.21.1 modpacks.

## [0.1.0-beta.1] - 2026-11-08

First public beta.

### Added
- Straight track at 5°, 15°, 30° or 45° steps, set per player and per world (goggles + track + **G**).
- Turns like Create's: the smallest one, or the widest with **Left Control**.
- **Left Alt** for straight track, **Y** to keep the height, **X** to keep the grade.
- Slopes that join like Create's: free ends lie flat, joints tilt when the hill continues.
- Stations, signals and trains on angled track; Create Track Map draws it without gaps.
- Goggle overlay with the angle, step and grade; survival track cost shown like in Create.
- Steam 'n' Rails: the preview shows wide / narrow gauge and monorail.
- Debug tools: show joints, remove "ghost" track graph nodes around the player.

### Known limitations
- Trains are assembled on 0°/45° track (as in Create), but stop at stations on angled track.
- Girders and paving are not applied to angled pieces yet.
- Angled track cannot connect to Create's steep ramp track (the 1:1 slope blocks); Create's own smooth slopes work fine.

[Unreleased]: https://github.com/DavidoskiCZ/create-railways-unlimited/compare/v0.3.0-beta.2...HEAD
[0.3.0-beta.2]: https://github.com/DavidoskiCZ/create-railways-unlimited/compare/v0.3.0-beta.1...v0.3.0-beta.2
[0.3.0-beta.1]: https://github.com/DavidoskiCZ/create-railways-unlimited/compare/v0.2.0...v0.3.0-beta.1
[0.2.0]: https://github.com/DavidoskiCZ/create-railways-unlimited/compare/v0.2.0-beta.1...v0.2.0
[0.2.0-beta.1]: https://github.com/DavidoskiCZ/create-railways-unlimited/compare/v0.1.0-beta.3...v0.2.0-beta.1
[0.1.0-beta.3]: https://github.com/DavidoskiCZ/create-railways-unlimited/compare/v0.1.0-beta.2...v0.1.0-beta.3
[0.1.0-beta.2]: https://github.com/DavidoskiCZ/create-railways-unlimited/compare/v0.1.0-beta.1...v0.1.0-beta.2
[0.1.0-beta.1]: https://github.com/DavidoskiCZ/create-railways-unlimited/releases/tag/v0.1.0-beta.1
