# Blue Prince-lite

A text adventure in Clojure, inspired by *Blue Prince*. You explore a mansion that builds itself
as you go: each time you open an unexplored door, you **draft** one of three random rooms to place
there. Find 3 keys, unlock the stand in the Antechamber, pass the White Hall, and claim the blue
crown in the Throne Room, all within 40 steps a day. When the day ends, the mansion resets.

Made for CS 296 (Clojure).

- **[DEMO.md](DEMO.md)**: how to play, every command, a basic day example, and a way to reach the ending without RNG.
- **[DESIGN.md](DESIGN.md)**: the full design (every room, the economy, and the day-reset rules).

## Requirements

The [Clojure CLI](https://clojure.org/guides/install_clojure) (`clojure`) and Java.

## Playing

From this folder (the one containing `deps.edn`):

```
clojure -M:run
```

Type `help` in the game for the commands, and `quit` to exit.

## Running the tests

```
clojure -M:test
```

## Working at a REPL

In VS Code with Calva, jack in (`Ctrl+Alt+C Ctrl+Alt+J`, project type **deps.edn**, no aliases)
and evaluate forms with `Alt+Enter`.

From a terminal:

```clojure
$ clojure -M -r
user=> (require 'adventure.core :reload)
user=> (in-ns 'adventure.core)
adventure.core=> (respond init-state [:interact])
```

## Layout

```
deps.edn                         dependencies; :run and :test aliases
src/adventure/core.clj           the game
test/adventure/core_test.clj     tests
DEMO.md                          demo guide
DESIGN.md                        full design
```
