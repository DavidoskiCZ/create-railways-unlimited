# Changelog

All notable changes to this mod. Each release on GitHub takes its notes from the section of its version.

## [Unreleased]

### Added
- Speaker block (work in progress, announcements do not play on their own yet): pick stations with it in hand like
  a Mechanical Arm's targets, then place it on any side of a block. Its screen sets how far it is heard and the
  platform number of each station, can highlight a station through walls, and copies settings to other speakers.
  Broken stations are unlinked by themselves.
- Announcement editor for speakers: announcements made of triggers, conditions and steps picked from predefined
  blocks and shown like code (indented blocks with "else if", "else" and "end" lines), shared by all speakers
  linked to the same stations and tried out right in the editor. Steps: play a file, play the file named like a
  value such as the next station (a list plays each item), pauses, variables ("set x = value or a function's
  result"), if / else if / else with "all" or "any" conditions, for each item of a list, repeat N times, break,
  function calls, return a value (or end the announcement). Values are texts, numbers and lists. Conditions
  compare, look for contained text or list items, check for empty values and numbers. Shared functions with
  parameters (text, number, list), a description and a return value; on servers only operators can change them.
  Built-in functions that come with the mod and work with any language: split "S12" into letters and digits,
  split at a separator, at spaces or into characters, parts of texts, lists, arithmetic, digits and place values
  of numbers, seconds to h/min/s. "Try"
  shows a trace of what ran: branches, loop rounds, variable values, files played or missing, warnings. Rules are
  plain data with limits on steps, nesting, loops and list size, so an announcement always ends. Names of
  functions, parameters and variables have no spaces. Values are picked in a browser like the functions:
  own text, variables and game values in groups, each with a description and its example value.
  "Set variable" shows the variables already there; a click puts the name in.
  Each announcement, jingle and function is saved on its own with "Save" (the editor stays open); "Back" asks
  about unsaved changes. Switching, moving and deleting (after asking) in the lists save right away, so the lists
  only have "Close". Several players can edit at once: open lists show the others' changes as they come, and
  saving over something someone else saved in the meantime asks whether to overwrite it or load their version.
  Calls keep working when a shared function is renamed. Values go to parameters in their order, like in code;
  parameters are reordered with ↑↓; saving a function whose parameters were moved, removed, put in between or
  had their names swapped says how many calls pass values that
  now go elsewhere and offers the list of them. A parameter can have a default value for calls that pass nothing,
  shown as "name = default"; such parameters go last, and calls leave out the ones they pass nothing to. Calls of
  a deleted function, or with more values than it has parameters (the extra ones crossed out), are shown in red
  with ⚠.
  "Usages" in the function list shows where a function is called (speaker groups with the announcement or jingle,
  speakers linked to no station, trains, other functions) and copies the list to the clipboard or writes it on an
  empty Create clipboard in the inventory, named after the function; deleting a function offers it too.
  Built-in functions and game values that may become deprecated in later versions keep working in existing
  announcements; they are no longer offered and are shown in orange with ⚠ and the replacement to use.
  Steps can be copied, cut and pasted (buttons or Ctrl+C / Ctrl+X / Ctrl+V, Delete deletes); shift+click selects
  several steps in a row, which also move and delete together. The clipboard holds them as text, so they can be
  pasted in another speaker, world or server, or sent to someone; pasting checks the usual limits.
  Whole announcements and functions copy and paste the same way in their lists; a pasted one opens in the editor
  as a new one and is added with "Save".
  The sound browser's top box follows where the player clicks (the folder opened, the file picked); typing in it
  searches as before. In "play file by value", clicking a folder of the library fills in the step's folder.
- Speakers linked to stations announce on their own: a train approaching this very platform (seconds or blocks
  before it arrives), the departure of a standing train coming close (for timed waits) and periodically. Every
  matching announcement plays, queued one after another. "Every N seconds" plays wherever the speaker is (at a
  station, alone, on a train), from either list; turn the announcement off to silence it.
- "Terminus" instruction for Create train schedules: marks the end stations of a line, so announcements know a
  train's destination (the next terminus; in a terminus already the way back). It only informs, the train drives
  as before. Without it the destination is the schedule title, else the last station.
- Speakers on trains: click them on an assembled train to edit. All speakers of a train share their
  announcements (the newest win when a train is assembled): approaching the next stop (seconds or blocks), departure
  coming close, some time or distance after departing, and periodically; only trains driving by schedule announce.
  The sound travels with the carriage.
- Each player hears an announcement once, the same in both ears anywhere in range of a speaker of the station
  group or train: at full volume up to 60 % of the nearest one's range and fading out beyond, so more speakers
  only widen the area. Client options: hear it from the direction of the speakers around (between them, nearer
  ones pulling more, moving smoothly), and a speaker volume of up to 250 %. A button next to a speaker's range shows
  where its group is heard: bands on the ground at the edge of the range and of full volume, around each of the
  group's loaded speakers, until turned off again.
- Announcements that are not yours are turned down (20 % by default, adjustable): on a train everything but its
  own announcements, elsewhere train announcements and those of farther stations playing at the same time.
- Passing triggers: "Train passes through" for stations and "Passing a station" for trains, seconds or blocks
  before a train runs through a waypoint of its schedule (Steam 'n' Rails' "Waypoint through Station"; any "travel
  to" without wait conditions). Waypoints never count as arrivals or as the next stop.
- Train delays: each trip between two schedule points is compared with its cleanest run (at first with what the
  train's physics allows), the delay adds up over the stops and goes back to zero at a time-of-day wait or a
  terminus; kept in the world. New trigger "Train late, each further N s" at stations the train will stop at
  before its next terminus and on trains, and the values [delay min] / [delay s] in every train announcement
  (whole minutes and the seconds left over, so "5 min 30 s" is 5 and 30).
- Optional Create Railways Navigator support: with it installed, announcements take its delays (at a station its
  forecast for that stop, so time made up at earlier stops by its "Dynamic Delay" is counted in).
- Server option "Navigator: real clock": with Create Railways Navigator installed, its clock shows the server's
  real time of day (one real second per second) while day and night in the world go on as always. Navigator's
  time then no longer jumps when players sleep or /time set is used, so its timetables stay intact. Day numbers
  stay the world's vanilla days. A client option shows Navigator's times with seconds (hh:mm:ss) while the real
  clock is on. On the real clock Navigator's durations (departure in, transfer, journey) read in real time,
  e.g. "12m 30s" or "02h 24m 12s", and so do the boards' delays ("Delay approx. 1m 30s").
- Delay announcements only tell a delay bigger than any they told before: at a station until the train arrives
  there, on a train until its journey starts afresh (terminus, time-of-day wait); kept over restarts. Going
  past a terminus (stopping there or passing through) starts every station afresh, so each new run of a line
  tells its delay at least once. A delay that
  shrinks and grows back, or wavers at a step's edge, is not told again, and a station linked with several
  platforms tells it once, not once per platform. A train on its way to another platform of the station (e.g.
  waiting at a signal before it) counts as coming too.
- Client option "Navigator: arrival and departure": Create Railways Navigator shows both times of a stop where it
  shows only one (Travel Companion, Route Details, station boards, passenger information, station departures,
  journey notifications). New announcement values [arrival h/min/s] and [departure h/min/s] (seconds with the real
  clock): the timetable times from Navigator at the station, on a train for the stop it stands in or heads to.
  On the departure board, as on the platform boards, the time column fits these times and a late train's real
  time goes under its scheduled one.
  "Train terminates here" stays in the train's row of the departure board instead of also running across the
  info line at the bottom, and without the exclamation mark.
  The passenger information's stop list shows a late stop's delay alone, e.g. "(+1m 30s)", instead of a second
  time.
- With Create Railways Navigator, trains whose schedule marks a terminus show the nearest terminus ahead as their
  destination (boards, train displays, Travel Companion) instead of the schedule's last station or title; at the
  terminus itself "Terminates here"; the stops "via" end at that terminus, and the train's own displays
  (destination, passenger information) show only the trip it is on, from the terminus it set out from to the next.
  The Terminus instruction has an option for when the way back shows there: after arrival (default, as announcements
  did so far), after departure, or never (the train goes to a depot; Navigator then shows no departure from there).
  Announcements follow the same option.
- Jingles for a speaker group or train: an intro before the first announcement of a run, a separator between
  queued ones and an outro once the queue is empty; each is a list of steps like an announcement, empty ones are
  skipped. "Try" plays a rule with its jingles; each jingle can be tried alone.
- Passing triggers are offered only with Steam 'n' Rails installed (its waypoints are what they react to).
- Server option for who may change speakers (anyone by default, or only operators); others get read-only screens.
- Shared sound library for speakers: `.ogg`, `.wav` and `.mp3` files in `config/railways_unlimited/sounds` (with
  subfolders) are sent to players when they join and can be browsed and previewed in game.
  `/railways_unlimited sounds reload` picks up changed files. MP3 decoding uses JavaMP3 (MIT). Players keep the
  files in a cache named by their hash (never by a name from the server); one server may fill at most the client
  option "Speaker sound cache" (512 MB by default), and sounds no server used for 30 days are deleted, the oldest
  unused ones also when the cache grows past that size. The server sends each file to a player once per index,
  and "Try" plays at most once a second per player.

- Server option "Navigator: keep delays" (off by default): with Create Railways Navigator, a train with at least
  one "Dynamic Delay" wait keeps its delay until it has caught up, instead of Navigator re-anchoring its timetable
  every few schedule sections. Trains without one still re-anchor at each new section (they cannot catch up).

- Announcement values [line] and [category] with Create Railways Navigator: the train line and train category of
  the schedule section (Navigator's "travel section" instruction) the train is on at that stop, e.g. to play
  `lines/[line].ogg`. Empty without Navigator or when the section names none.

- Server option "Track Map: line, destination and delay" (off by default): with Create Track Map, hovering a train
  that drives by schedule on its web map shows its line (from Create Railways Navigator) and destination, e.g.
  "S1 → C" (without a line its name), and trains are drawn green, orange or red by their delay (orange from 60 s,
  red from 300 s, both adjustable).

### Fixed
- With Create Railways Navigator, a late train keeps its delay when the world is loaded again; Navigator anchored
  its timetable anew there, so the train suddenly ran on time.
- Turning while clicking with track (e.g. from 175 to 180 degrees) could leave the client and the server deciding
  differently: the track only flickered and anchors were left behind with no track. The heading the click was made
  with now reaches the server first.
- "Play file by value" did not find files when the folder started with "/" (e.g. "/numbers/"); leading slashes
  and backslashes in the folder no longer matter.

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

[Unreleased]: https://github.com/DavidoskiCZ/create-railways-unlimited/compare/v0.1.0-beta.3...HEAD
[0.1.0-beta.3]: https://github.com/DavidoskiCZ/create-railways-unlimited/compare/v0.1.0-beta.2...v0.1.0-beta.3
[0.1.0-beta.2]: https://github.com/DavidoskiCZ/create-railways-unlimited/compare/v0.1.0-beta.1...v0.1.0-beta.2
[0.1.0-beta.1]: https://github.com/DavidoskiCZ/create-railways-unlimited/releases/tag/v0.1.0-beta.1
