# Demo guide: The Mansion

A text adventure inspired by *Blue Prince*. You explore a mansion that builds itself as you go:
each time you open an unexplored door, you **draft** one of three rooms to place there.

## Running it

From the project folder (the one containing `deps.edn`):

```
clojure -M:run      # play the game
clojure -M:test     # run the tests
```

Type `help` in the game for the command list. `quit` (or Ctrl+D) exits.

## The goal

1. Collect **3 keys**. They're found in the **Storage Closet**, **Nook** and **Sanctum** (rare
   rooms), or one can be bought as a **master key** in the **Shop** for 6 gold.
2. Draft the **Antechamber** and type `use key` three times to fill its stand.
3. Go through a **north** door to draft the **White Hall**, then go north again to the
   **Throne Room** (it costs **5 gems** to enter).
4. `take blue crown` to win.

You get **40 steps per day**. Only moving costs a step. The day ends when you run out of steps,
when no unexplored doors are left, or when you type `sleep`. On a new day the mansion resets, but
keys already placed in the stand and anything stored in the **Coat Check** carry over.

## Commands

| Command | What it does |
|---|---|
| `n` / `north` / `go north` (and `s`, `e`, `w`) | Move. An unexplored door shows 3 rooms to draft. |
| `draft 1` / `draft 2` / `draft 3` | Build that room and walk in. |
| `reroll` | Swap the 3 choices for new ones (1 gold). |
| `look` | Long description, doors and visible items. |
| `examine <item>` | An item's description (e.g. `examine egg`, `examine stand`). |
| `i` / `inventory` | Gold, gems, keys, carried items, and stand progress. |
| `take <item>` / `pick up <item>` | Pick up an item (e.g. `take apple`). |
| `drop <item>` | Drop a carried item. |
| `eat <food>` | Eat carried food for extra steps. |
| `interact` | Each room's special action (find gems or gold, read a note, get a book recommendation...). |
| `use key` | Put a key in the Antechamber's stand. |
| `buy <thing>` | In the Shop (`buy gem`, `buy master key`) or Dining Hall (`buy fish`, `buy apple`...). |
| `store gold 3` / `withdraw gems 2` | Coat Check storage. |
| `open silver box`, `guess 4721`, `lift` | Parlor puzzle, Grue Pen safe, Weight Room. |
| `steps`, `sleep`, `help`, `quit` | Steps left, end the day, command list, exit. |

## A suggested 5-minute run

Rooms are random, so exact rooms will differ, but this order shows each feature:

1. `look`, then `interact` in the Foyer (the bust hides 2 gems). Type `i` to see them.
2. `n` to open the north door. Each choice lists its doors; the one you came through is marked
   "(back)". Type `draft 1` (or `reroll` if you have gold).
3. In the new room, try `interact` and `look`. Keep drafting through unexplored doors.
4. If you draft a **Kitchen**, `take` the fruit, then `examine`, `drop` and `take` it again, then `eat` it.
5. If you draft a **Nook**, `take egg` and `interact` to find a key.
6. Type `sleep` to end the day and see the reset (Day 2 starts back in the Foyer).

## Seeing the ending without the luck

Reaching the crown by hand takes several days of random drafts. To jump to the ending, start a REPL
from the project folder with `clojure -M -r` and paste:

```clojure
(require 'adventure.core)
(in-ns 'adventure.core)
(def s (respond (-> init-state
                    (assoc :stand-keys 3)                ; stand already unlocked
                    (assoc-in [:adventurer :gems] 5)     ; enough to enter the throne room
                    (assoc :pending-draft {:from :foyer :dir :north :choices [:white-hall]}))
                [:draft 1]))                             ; build the White Hall
(def s (respond s [:north]))                             ; offers only the Throne Room
(def s (respond s [:draft 1]))                           ; pays 5 gems
(respond s [:take :blue :crown])                         ; "Welcome home."
```

The test file (`test/adventure/core_test.clj`) also walks through the stand, White Hall, Throne
Room and win.

## Where the assignment requirements are

| Requirement | Where |
|---|---|
| At least 8 rooms | 23 room types in `room-templates` in `src/adventure/core.clj`. The mansion starts with the Foyer, and drafting builds the rest. |
| An object that transforms | The Antechamber stand: `empty-stand` → `stand-1` → `stand-2` → `unlocked-stand` as keys go in (`use-key`). |
| An action with an object that's required to win | `use key` on the stand (3 keys required), then `take blue crown`. |
| Required verbs | Directions, `look`, `examine`, `i`/`inventory`, `take`, `drop`, `quit`, all in `respond`. |
| State shape | `:rooms`, `:items` and `:adventurer` (with `:location`, `:inventory`, `:tick`, `:seen`), plus extra keys for drafting, steps and day carry-over. |

## Spoilers

- The safe in the **Grue Pen** opens with `guess 4721`. The code is on the note in the **Security Room**.
- The **Parlor** box puzzle's answer is the **silver** box.
