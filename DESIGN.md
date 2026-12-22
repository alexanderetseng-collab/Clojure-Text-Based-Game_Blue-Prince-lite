# Design: Blue Prince–style mansion adventure

The full game design, worked out in chat on 2026-12-21. Room text is mine, with light typo fixes.
Implemented in `src/adventure/core.clj` (tested in `test/adventure/core_test.clj`).

---

## Goal and win path

1. Explore the mansion by **drafting** rooms (pick 1 of 3) through unexplored doors.
2. Find **3 keys** (from the Storage Closet, the Nook and the Sanctum, or buy the master key).
3. Draft the **Antechamber** and `use key` on its stand three times. Each key prints a gear message
   (1/3, 2/3), and the third prints the unlock message.
4. Draft the **White Hall**: once the stand is unlocked, it is guaranteed as a choice on any north door.
5. Draft through the White Hall's north door. The only choice is the **Throne Room**, which costs
   **5 gems** to enter.
6. `take blue crown` → **"Welcome home"** → the game ends (win).

**Transforming object (assignment requirement):** the Antechamber stand. Model it as an item in the
room's `:contents` that gets swapped as keys go in:
`:empty-stand` → `:stand-1` → `:stand-2` → `:unlocked-stand`.

**Object required to win:** the keys in the stand, then the blue crown.

---

## Core rules

| Rule | Decision |
|---|---|
| Map | Free graph, with no coordinates. Drafting through a door links both rooms both ways (`:north` ↔ `:south`, and so on). |
| Door fit | Only offer rooms that have a door facing back. Dead-end rooms (no doors listed) fit any direction: their only door is the one you came in through. |
| Start | The Foyer. Its north, east and west doors all start unexplored. |
| Steps | **40 per day.** Only a successful move costs 1. Drafting is free. Eating gives steps. A `steps` verb shows how many are left. (Raised from 20 after playtesting.) |
| Day ends when | Steps reach 0, **or** no unexplored doors are left (automatic), **or** the player types `sleep`. |
| Counters | `:gold`, `:gems` and `:keys` are numbers in `:adventurer`. Unique items (fruit, egg, blue crown) go in the `:inventory` set. |
| Interact | Each room *type* pays out **once per day**. A second Den drafted on the same day gives nothing. Flavor interactions (Library, Weight Room) always work. |
| Keys | One per key room **for the whole game**. A key placed in the stand is gone for good, so that room never gives a key again. A carried key that wasn't placed **returns to its room** when the day ends. |
| Master key | Shop, 6 coins. It counts as one key in the stand. |

### Drafting

- Walking through an unexplored door shows 3 rooms from the pool, each with **its doors listed**.
- `draft 1` / `draft 2` / `draft 3` picks one. The player then enters that room (costs 1 step).
- `reroll` costs **1 coin**, gives 3 new choices, and can be used any number of times.
- The pool is **weighted, and repeats are allowed**: common = 3, uncommon = 2, rare = 1.
- **Antechamber guarantee:** forced into the choices once the player has 3 keys (carried + placed)
  **or** after 6 drafts that day, whichever comes first.
- **White Hall guarantee:** once the stand is unlocked, every draft through a **north** door includes
  the White Hall (until it's built). The Antechamber leaves the pool once it's built or unlocked.
- **White Hall's north door:** the only choice is the Throne Room.
- While a draft is pending (`:pending-draft` in state), the choices are shown each turn. Other
  commands (look, i, ...) still work; **walking away** cancels the draft and the door stays unexplored.

### Day reset

| Resets | Carries over |
|---|---|
| Rooms (back to just the Foyer), steps, carried gold, carried gems, carried items, carried keys (they go back to their rooms), interact flags, draft count | Gold **and** gems stored in the Coat Check · keys placed in the stand · which key rooms are permanently empty |

---

## Economy

| Where | What | Cost / effect |
|---|---|---|
| Shop | Gem | 3 coins |
| Shop | Master key | 6 coins |
| Dining Hall | Fried egg | 3 coins, +4 steps when eaten |
| Dining Hall | Apple / banana / orange | 2 coins each (+1 / +1 / +2 steps) |
| Dining Hall | Grilled fish with sautéed green beans | 4 coins, +7 steps |
| Anywhere | Reroll a draft | 1 coin |
| Throne Room | Entry | 5 gems |

Gold Room payout starts at 5 coins. Tune it after playtesting.

---

## Rooms

Rarity: **rare** = holds a key, **uncommon** = gives coins or gems, **common** = everything else.
**Special** rooms are the start room or are forced into a draft.

### Special

**Foyer** (start) · doors N, E, W
> Stone busts of the past heads of the estate run along the sides of the white marbled room. You see
> an odd-looking bust that looks shifted to the side in order to cover something on the wall.

Interact → 2 gems (once per day). No key.

**Antechamber** (in the pool, guaranteed as described above) · doors N, S, E, W (all open)
> The antechamber is open and spacious. Its white walls and strange silence give you a moment to find
> calm, as you see a peculiar stand at the center. The stand has 3 keyholes; you figure you should use
> your keys.

`use key` → "You hear a deep rumbling in the mansion and a gear click into place. 1/3" (then 2/3).
On the 3rd key:
> You hear gears turning, a shift in the mansion that fills you with an unmistakable certainty. You
> must pass the White Hall and find the throne.

**White Hall** · doors S, N
> A long white hall, as elegant as it is plain. Yet its emptiness gives you a feeling of anticipation
> for what awaits beyond its far door.

Message when its door comes up: "A cold, bright draft comes from beyond this door. The White Hall must
lie through here." On drafting: "The hall unrolls before you, white and silent. The throne is close now."
Its north door: "...Behind it you sense only one room, and it has been waiting for you."

**Throne Room** · door S · costs 5 gems, paid when you draft it (refused if you have fewer)
> Tall windows pour pale light across a long blue carpet that runs to a raised dais. The throne at its
> top is carved from dark wood and inlaid with sapphire, and on its seat rests a crown of deep blue,
> waiting as if it has waited for you all along.

Contains the blue crown.

`take blue crown` → **"Welcome home"** → win.

### Rare (key rooms)

**Storage Closet** · dead end
> You find a storage room full of stuff you would expect to find from someone's childhood. The boxes
> and shelves are filled with old toys, clothes, and trinkets. Amidst the clutter, you find a key, a
> gem, and one gold coin.

Interact → 1 key (once per game), 1 gem, 1 gold.

**Nook** · doors S, W
> You find a reading room. A leather Victorian armchair sits in the corner; the ground around it is
> littered with books upon books. On the opposite side there are a few rows of bookshelves with
> hundreds of slightly worn books. You notice a glint between two older-looking books.

Interact → 1 key (once per game). Also contains an **egg** to take (+4 steps when eaten).

**Sanctum** · doors N, S, E, W
> The room looks to be quite large, with short stone barriers up to your stomach surrounding a central
> grassy area. Inside it stands an ominously towering statue of an angel. Regal and holy, standing
> with a sense of assuredness, raising itself up towards the opening in the roof, adorned with crown
> and scepter. After walking around the perimeter, there seems to be a way to get into the central
> area: parts of the wall can be pushed to reveal a path in.

Interact → reach the statue and find a key at its feet (once per game).

### Uncommon (coins / gems)

**Nursery** · dead end
> You enter a lavender purple room with flowers plastered across the walls. Two king-sized beds lie
> perpendicular to a large dark-wooden bookshelf that seems to hold memoirs and records of the estate.
> On the nightstand you find a gem.

Interact → 1 gem and +5 steps.

**Den** · doors N, S, W
> The room is dimly lit, warmly brightened by the mellow flame in the brick fireplace. The room
> reminds you of a wooden cabin, cozy and isolated. There are two sofas facing each other around the
> center of the room, with a small round table and an ornate candelabra; at its base, a gem glistens
> in the orange firelight.

Interact → 1 gem.

**Courtyard** · doors N, S, E
> This room is an open space. There is no roof, and you can see the clouds roll on overhead and the
> sun peer through them. The greenery is well kept, and there is a fountain in the middle. You see
> some gold coins and crystalline jewels in it.

Interact → 3 gold, 1 gem.

**Gold Room** · doors W, E
> Like the name implies, the room is full of gold, but unfortunately for you it is all locked behind
> walls of glass. The riches glisten slightly out of reach, calling for you to free them from their
> confines. But today is your lucky day: you find an envelope on the ground with 5 gold coins,
> addressed to a name you do not recognize.

Interact → 5 gold.

**Boudoir** · doors N, S, E, W
> A private salon with a plethora of fainting couches and chaise lounges, with enough regality to
> remind you of their importance.

Interact → 1 gem.

**Parlor** (the starter's 3-box puzzle) · doors E, W
> (Keep the starter's box puzzle text.)

`open silver box` (the correct one) → 1 gold, 1 gem. A wrong box seals the puzzle for the day.

**Grue Pen** (safe room) · doors E, W, S
> It is very dark, and something breathes slowly in the corner. Luckily it seems to be asleep. Against
> the far wall stands a heavy iron safe with a four-digit keypad.

Interact → "There's a safe with a keypad. Try `guess <code>`."
`guess 4721` → "The safe opens and you find a gem and 2 gold, and a little note that says: *you are
loved, hope you have a good day*." A wrong code → "Nothing happens."

### Common

**Kitchen** · doors N, W
> Cabinets line the walls, full of spices and ingredients. The aroma of the rustic wood mixes with the
> warm, earthy smells from their holdings.

Contains one fruit, chosen when the room is drafted: apple, banana or orange (1/3 chance each).

**Library** · doors N, E
> You find yourself in a large library room.

Interact → recommends one of: *The Very Hungry Caterpillar*, *Brave New World*, *The Brothers
Karamazov*. (Always works.)

**Coat Check** · dead end
> You can store your gold and gems here.

`store gold N` / `store gems N`, then `withdraw gold N` / `withdraw gems N`, any time while you're
in the room. Stored amounts survive the day reset.

**Shop** · doors S, N, W
> The room you enter looks to be some sort of shop. You hear the ring of a bell as the door opens, and
> looking up you see their deal: "3 coins for a gem" and the master key for 6 coins.

`buy gem`, `buy master key`.

**Dining Hall** · doors S, W, N
> The smell of food coats your nose. The room looks like a fancy hall repurposed into an eating area.
> The main dining table is lined with porcelain and presents you with delicious choices. You can spend
> your coins to buy some food: (food list).

`buy fried egg`, `buy apple`, `buy fish`, and so on.

**Security Room** · doors N, S, E, W
> You enter a room that looks to be a security room. It feels damp and sterile, illuminated with the
> green light of the monitors by the desk. The monitors show surveillance footage of rooms across the
> mansion, even rooms you have yet to see. You see yourself being recorded by a camera in the corner,
> and you wonder why there are so many cameras in the mansion. On the desk is a note with a code: 4721.

**Weight Room** · doors N, S, E, W
> A weight room with all sorts of equipment to meet your fitness needs.

`lift` → "You feel stronger." (Always works, no effect.)

---

## Verbs

| Verb | Notes |
|---|---|
| `n` `s` `e` `w`, `north` …, `go north` … | Required. A move into an unexplored door starts a draft. |
| `look` | Required. Prints the room's long description. |
| `examine <item>` | Required. |
| `i`, `inventory` | Required. Shows items plus counts, e.g. `3 gold, 2 gems, 1 key`. |
| `take <item>`, `pick up <item>` | `take` is required. Both do the same thing. |
| `drop <item>` | Required. |
| `quit` | Required. Sets `:done`. |
| `interact` | The room's event (see each room). |
| `draft 1/2/3`, `reroll` | Only while a draft is pending. |
| `eat <food>` | Any time. Adds steps and removes the food. |
| `use key` | Antechamber only. |
| `buy <thing>` | Shop, Dining Hall. |
| `store …`, `withdraw …` | Coat Check. |
| `guess <code>` | Grue Pen safe. `canonicalize` already turns `4721` into the number `4721`. |
| `lift` | Weight Room. |
| `steps` | Shows steps left (and maybe the day number). |
| `sleep` | Ends the day early. |
| `help` | Lists the verbs (nice for the demo). |

---

## Notes and open questions

- **Food:** `:inventory` is a set, so you can carry only one of each food at a time ("eat it first").
- **Step count:** 40 (was 20). Tune it after playtesting (`steps-per-day` at the top of `core.clj`).
  The other numbers to tune are there too: `throne-cost`, `reroll-cost`, `antechamber-after-drafts`,
  `prices`, and each room's `:reward`.

---

## Build order (all done)

1. **Basics:** a handful of these rooms connected **by hand** (no drafting), with every required verb
   working and the counters in `:adventurer`.
2. **Drafting:** unexplored doors, `:pending-draft`, door fit, weighted pool, reroll.
3. **Win path:** keys, the Antechamber stand transformation, White Hall, Throne Room, crown.
4. **Steps and day reset:** the 40-step limit, the three ways a day ends, the reset rules above.
5. **Economy and extras:** shop, dining hall, coat check carry-over, safe, the flavor verbs.

Keep `clojure -M:test` passing at each step.
