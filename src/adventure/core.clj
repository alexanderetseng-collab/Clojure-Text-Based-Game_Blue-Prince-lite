(ns adventure.core
  (:require [clojure.string :as str]
            [clojure.core.match :refer [match]]))

;; # Adventure: a Blue Prince–style mansion
;;
;; Explore the mansion by DRAFTING rooms: walk through an unexplored door,
;; pick 1 of 3 rooms, and it gets built there.  Find 3 keys, put them in the
;; Antechamber's stand, pass the White Hall, pay 5 gems to enter the Throne
;; Room, and take the blue crown.  You get 40 steps a day; when the day ends,
;; the mansion resets (see DESIGN.md for the full rules).
;;
;; Style: every action prints its output directly and returns the new state.

;; # Constants

(def steps-per-day 40)
(def safe-code 4721)
(def throne-cost 5)                     ; gems to enter the Throne Room
(def reroll-cost 1)                     ; gold per reroll
(def antechamber-after-drafts 5)        ; force the Antechamber on the 6th draft

(def opposite {:north :south :south :north :east :west :west :east})

(def rarity-weight {:common 3 :uncommon 2 :rare 1})

(def key-rooms #{:storage-closet :nook :sanctum})

(def food-steps {:egg 4 :fried-egg 4 :apple 1 :banana 1 :orange 2 :fish 7})

(def prices
  {:shop        {:gem 3 :master-key 6}
   :dining-hall {:fried-egg 3 :apple 2 :banana 2 :orange 2 :fish 4}})

(def books ["The Very Hungry Caterpillar" "Brave New World" "The Brothers Karamazov"])

;; # Room templates
;;
;; Every room type the mansion can build.  When a room is drafted, a copy of
;; its template becomes a real room in (:rooms state).
;;   :doors    the room's doors (an empty set means a dead end: its only door
;;             is the one you came in through)
;;   :rarity   :common / :uncommon / :rare are in the draft pool;
;;             :special rooms only appear through special rules
;;   :reward   what `interact` gives, once per room type per day

(def room-templates
  {:foyer
   {:name "Foyer" :title "in the foyer" :rarity :special :doors #{:north :east :west}
    :desc (str "Stone busts of the past heads of the estate run along the sides of the white marbled room.  "
               "You see an odd-looking bust that looks shifted to the side in order to cover something on the wall.")
    :hint "(Try: interact)"
    :reward {:gems 2}
    :reward-text "You slide the bust aside.  Tucked into a hollow in the wall are two gems."}

   :antechamber
   {:name "Antechamber" :title "in the antechamber" :rarity :rare
    :doors #{:north :south :east :west}
    :desc (str "The antechamber is open and spacious.  Its white walls and strange silence give you a moment to find calm, "
               "as you see a peculiar stand at the center.  The stand has 3 keyholes; you figure you should use your keys.")
    :hint "(Try: use key)"}

   :white-hall
   {:name "White Hall" :title "in the White Hall" :rarity :special :doors #{:north :south}
    :desc (str "A long white hall, as elegant as it is plain.  Yet its emptiness gives you a feeling of "
               "anticipation for what awaits beyond its far door.")}

   :throne-room
   {:name "Throne Room" :title "in the throne room" :rarity :special :doors #{:south}
    :desc (str "Tall windows pour pale light across a long blue carpet that runs to a raised dais.  "
               "The throne at its top is carved from dark wood and inlaid with sapphire, and on its seat rests a "
               "crown of deep blue, waiting as if it has waited for you all along.")
    :hint "(Try: take blue crown)"}

   ;; ---- rare: key rooms ----
   :storage-closet
   {:name "Storage Closet" :title "in the storage closet" :rarity :rare :doors #{}
    :desc (str "You find a storage room full of stuff you would expect to find from someone's childhood.  "
               "The boxes and shelves are filled with old toys, clothes, and trinkets.  "
               "Amidst the clutter, you find a key, a gem, and one gold coin.")
    :hint "(Try: interact)"
    :reward {:key true :gems 1 :gold 1}
    :reward-text "You dig through the clutter."}

   :nook
   {:name "Nook" :title "in the nook" :rarity :rare :doors #{:south :west}
    :desc (str "You find a reading room.  A leather Victorian armchair sits in the corner; the ground around it is "
               "littered with books upon books.  On the opposite side there are a few rows of bookshelves with hundreds "
               "of slightly worn books.  You notice a glint between two older-looking books.  An egg sits on the armchair.")
    :hint "(Try: interact, take egg)"
    :reward {:key true}
    :reward-text "You reach between the two old books."}

   :sanctum
   {:name "Sanctum" :title "in the sanctum" :rarity :rare :doors #{:north :south :east :west}
    :desc (str "The room looks to be quite large, with short stone barriers up to your stomach surrounding a central "
               "grassy area.  Inside it stands an ominously towering statue of an angel.  Regal and holy, standing with "
               "a sense of assuredness, raising itself up towards the opening in the roof, adorned with crown and scepter.  "
               "After walking around the perimeter, there seems to be a way to get into the central area: parts of the "
               "wall can be pushed to reveal a path in.")
    :hint "(Try: interact)"
    :reward {:key true}
    :reward-text "You push on the wall and a section swings inward.  You walk up to the statue's feet."}

   ;; ---- uncommon: coins and gems ----
   :nursery
   {:name "Nursery" :title "in the nursery" :rarity :uncommon :doors #{}
    :desc (str "You enter a lavender purple room with flowers plastered across the walls.  Two king-sized beds lie "
               "perpendicular to a large dark-wooden bookshelf that seems to hold memoirs and records of the estate.  "
               "On the nightstand you find a gem.")
    :hint "(Try: interact)"
    :reward {:gems 1 :steps 5}
    :reward-text "You take the gem and sit on the edge of a bed for a moment.  You feel rested."}

   :den
   {:name "Den" :title "in the den" :rarity :uncommon :doors #{:north :south :west}
    :desc (str "The room is dimly lit, warmly brightened by the mellow flame in the brick fireplace.  The room reminds you "
               "of a wooden cabin, cozy and isolated.  There are two sofas facing each other around the center of the room, "
               "with a small round table and an ornate candelabra; at its base, a gem glistens in the orange firelight.")
    :hint "(Try: interact)"
    :reward {:gems 1}
    :reward-text "You pick the gem up from the base of the candelabra."}

   :courtyard
   {:name "Courtyard" :title "in the courtyard" :rarity :uncommon :doors #{:north :south :east}
    :desc (str "This room is an open space.  There is no roof, and you can see the clouds roll on overhead and the sun "
               "peer through them.  The greenery is well kept, and there is a fountain in the middle.  "
               "You see some gold coins and crystalline jewels in it.")
    :hint "(Try: interact)"
    :reward {:gold 3 :gems 1}
    :reward-text "You roll up your sleeves and fish around in the fountain."}

   :gold-room
   {:name "Gold Room" :title "in the gold room" :rarity :uncommon :doors #{:east :west}
    :desc (str "Like the name implies, the room is full of gold, but unfortunately for you it is all locked behind walls "
               "of glass.  The riches glisten slightly out of reach, calling for you to free them from their confines.  "
               "But today is your lucky day: you find an envelope on the ground with 5 gold coins, addressed to a name "
               "you do not recognize.")
    :hint "(Try: interact)"
    :reward {:gold 5}
    :reward-text "You open the envelope.  Finders keepers."}

   :boudoir
   {:name "Boudoir" :title "in the boudoir" :rarity :uncommon :doors #{:north :south :east :west}
    :desc (str "A private salon with a plethora of fainting couches and chaise lounges, with enough regality to "
               "remind you of their importance.  Something sparkles between the cushions.")
    :hint "(Try: interact)"
    :reward {:gems 1}
    :reward-text "You dig between the cushions of a chaise lounge."}

   :parlor
   {:name "Parlor" :title "in the parlor" :rarity :uncommon :doors #{:east :west}
    :desc (str "Faded velvet chairs circle a low table.  On it sit three small boxes: brass, silver, and oak.  "
               "A card beside them reads: \"Exactly ONE box tells the truth.  Only one holds a prize.  "
               "You may open just one.\"  "
               "The BRASS box is engraved: \"The prize is in this box.\"  "
               "The SILVER box: \"The prize is not in this box.\"  "
               "The OAK box: \"The prize is not in the brass box.\"")
    :hint "(Try: open <color> box)"}

   :grue-pen
   {:name "Grue Pen" :title "in the grue pen" :rarity :uncommon :doors #{:east :west :south}
    :desc (str "It is very dark, and something breathes slowly in the corner.  Luckily it seems to be asleep.  "
               "Against the far wall stands a heavy iron safe with a four-digit keypad.")
    :hint "(Try: guess <code>)"}

   ;; ---- common ----
   :kitchen
   {:name "Kitchen" :title "in the kitchen" :rarity :common :doors #{:north :west}
    :desc (str "Cabinets line the walls, full of spices and ingredients.  The aroma of the rustic wood mixes with "
               "the warm, earthy smells from their holdings.  A piece of fruit sits on the counter.")
    :hint "(Try: take <fruit>)"}

   :library
   {:name "Library" :title "in the library" :rarity :common :doors #{:north :east}
    :desc (str "You find yourself in a large library room.  Shelves climb to the ceiling, and a reading lamp glows "
               "over a desk with a small sign: \"Ask for a recommendation.\"")
    :hint "(Try: interact)"}

   :coat-check
   {:name "Coat Check" :title "in the coat check" :rarity :common :doors #{}
    :desc (str "A narrow counter with rows of hooks and numbered cubbies behind it.  A sign reads: "
               "\"You can store your gold and gems here.  We'll keep them safe, even overnight.\"")
    :hint "(Try: store gold 3, withdraw gems 2)"}

   :shop
   {:name "Shop" :title "in the shop" :rarity :common :doors #{:north :south :west}
    :desc (str "The room you enter looks to be some sort of shop.  You hear the ring of a bell as the door opens, "
               "and looking up you see their deal: \"3 coins for a gem\" and the master key for 6 coins.")
    :hint "(Try: buy gem, buy master key)"}

   :dining-hall
   {:name "Dining Hall" :title "in the dining hall" :rarity :common :doors #{:north :south :west}
    :desc (str "The smell of food coats your nose.  The room looks like a fancy hall repurposed into an eating area.  "
               "The main dining table is lined with porcelain and presents you with delicious choices.  "
               "You can spend your coins to buy some food: fried egg (3 gold), apple, banana or orange (2 gold each), "
               "and grilled fish with sauteed green beans (4 gold).")
    :hint "(Try: buy fish, buy apple)"}

   :security-room
   {:name "Security Room" :title "in the security room" :rarity :common :doors #{:north :south :east :west}
    :desc (str "You enter a room that looks to be a security room.  It feels damp and sterile, illuminated with the "
               "green light of the monitors by the desk.  The monitors show surveillance footage of rooms across the "
               "mansion, even rooms you have yet to see.  You see yourself being recorded by a camera in the corner, "
               "and you wonder why there are so many cameras in the mansion.  On the desk is a note with a code: 4721.")}

   :weight-room
   {:name "Weight Room" :title "in the weight room" :rarity :common :doors #{:north :south :east :west}
    :desc "A weight room with all sorts of equipment to meet your fitness needs."
    :hint "(Try: lift)"}})

;; # Items

(def stand-items [:empty-stand :stand-1 :stand-2 :unlocked-stand])

(def init-items
  {:egg {:name "an egg" :desc "A plain brown egg.  Eating it restores 4 steps."}
   :fried-egg {:name "a fried egg" :desc "Crispy at the edges, runny in the middle.  Restores 4 steps."}
   :apple {:name "an apple" :desc "A shiny red apple.  Restores 1 step."}
   :banana {:name "a banana" :desc "A ripe banana.  Restores 1 step."}
   :orange {:name "an orange" :desc "A juicy orange.  Restores 2 steps."}
   :fish {:name "grilled fish with sauteed green beans"
          :desc "A generous plate of grilled fish with sauteed green beans.  Restores 7 steps."}
   :blue-crown {:name "the blue crown"
                :desc "A crown of deep blue sapphire.  Whoever wears it inherits the mansion."}
   :safe {:name "a safe" :fixed true
          :desc "A heavy iron safe with a four-digit keypad.  (Try: guess <code>)"}
   :empty-stand {:name "an empty stand" :fixed true
                 :desc "A white stone stand with three empty keyholes.  (Try: use key)"}
   :stand-1 {:name "a stand with one key" :fixed true
             :desc "A white stone stand.  One keyhole holds a key; two are still empty."}
   :stand-2 {:name "a stand with two keys" :fixed true
             :desc "A white stone stand.  Two keyholes hold keys; one is still empty."}
   :unlocked-stand {:name "an unlocked stand" :fixed true
                    :desc "All three keys are turned.  Somewhere in the mansion, the way to the throne is open."}
   ;; Counted things (shown by examine when you have some)
   :gem {:name "a gem" :desc "A glittering gem.  The Throne Room asks for 5 of them."}
   :gold {:name "gold" :desc "Gold coins.  Spend them in the Shop or Dining Hall, or on rerolls."}
   :key {:name "a key" :desc "A key.  The Antechamber's stand has three keyholes."}})

;; # Initial state

(def init-rooms
  {:foyer (-> (room-templates :foyer)
              (select-keys [:title :desc])
              (update :desc str "  " (get-in room-templates [:foyer :hint]))
              (assoc :type :foyer
                     :dir {:north :unexplored :east :unexplored :west :unexplored}
                     :contents #{}))})

(def init-adventurer
  {:location :foyer
   :inventory #{}
   :tick 0
   :seen #{}
   :steps steps-per-day
   :gold 0
   :gems 0
   :keys []})          ; where each carried key came from, e.g. [:nook :master]

(def init-state
  {:rooms init-rooms
   :items init-items
   :adventurer init-adventurer
   :day 1
   :next-id 1
   :drafts 0                  ; drafts made today
   :interacted #{}            ; room types whose reward was taken today
   :pending-draft nil         ; {:from room-id :dir dir :choices [types]}
   ;; These survive the day reset:
   :stand-keys 0
   :spent-key-rooms #{}       ; key rooms whose key is in the stand for good
   :coat-check {:gold 0 :gems 0}})

;; # Parsing

(defn maybe-int [input]
  (if (re-matches #"-?[0-9]+" input)
    (parse-long input)
    (-> input str/lower-case keyword)))

(defn canonicalize
  "Turn an input line into a vector of keywords (and numbers).
  \"Go North!\" => [:go :north]    \"draft 2\" => [:draft 2]"
  [input]
  (->> (str/split (str/lower-case input) #"[^a-z0-9-]+")
       (remove str/blank?)
       (mapv maybe-int)))

(def item-aliases
  {:gems :gem :coin :gold :coins :gold :keys :key :crown :blue-crown
   :grilled-fish :fish :stand :empty-stand})

(defn words->item
  "Turn the words after a verb into one item keyword.
  [:the :blue :crown] => :blue-crown"
  [words]
  (let [words (remove #{:the :a :an :some} words)]
    (when (seq words)
      (let [k (keyword (str/join "-" (map #(if (keyword? %) (name %) (str %)) words)))]
        (get item-aliases k k)))))

;; # Small helpers

(defn here [state] (get-in state [:adventurer :location]))
(defn current-room [state] (get-in state [:rooms (here state)]))
(defn current-type [state] (:type (current-room state)))
(defn template-name [type] (get-in room-templates [type :name]))

(defn item-name
  "The printable name of an item keyword."
  [state item]
  (get-in state [:items item :name] (name item)))

(defn plural [n word]
  (str n " " word (when (not= n 1) "s")))

(defn amounts-str
  "{:gold 3 :gems 1 :keys 1} => \"3 gold, 1 gem, 1 key\""
  [{:keys [gold gems keys steps]}]
  (->> [(when (pos? (or gold 0)) (str gold " gold"))
        (when (pos? (or gems 0)) (plural gems "gem"))
        (when (pos? (or keys 0)) (plural keys "key"))
        (when (pos? (or steps 0)) (plural steps "step"))]
       (remove nil?)
       (str/join ", ")))

(defn rooms-of-type [state type]
  (filter #(= type (:type %)) (vals (:rooms state))))

(defn on-map? [state type] (boolean (seq (rooms-of-type state type))))

(defn stand-unlocked? [state] (>= (:stand-keys state) 3))

(defn total-keys
  "Keys carried plus keys already in the stand."
  [state]
  (+ (count (get-in state [:adventurer :keys])) (:stand-keys state)))

(defn key-available?
  "Can this key room still give out its key?"
  [state type]
  (and (contains? key-rooms type)
       (not (contains? (:spent-key-rooms state) type))
       (not (some #{type} (get-in state [:adventurer :keys])))))

;; # Status

(defn exits-str
  "\"north (unexplored), south\" for a built room's doors."
  [room]
  (str/join ", " (for [d [:north :south :east :west]
                       :let [dest (get-in room [:dir d])]
                       :when dest]
                   (str (name d) (when (= dest :unexplored) " (unexplored)")))))

(defn doors-str
  "Describe a room type's doors as seen from a draft through door `dir`.
  The door you'd come in through is marked (back)."
  [type dir]
  (let [doors (get-in room-templates [type :doors])
        entry (opposite dir)]
    (if (empty? doors)
      "dead end (only the door you came through)"
      (str/join ", " (for [d [:north :south :east :west] :when (contains? doors d)]
                       (str (name d) (when (= d entry) " (back)")))))))

(defn print-draft-choices [state]
  (let [{:keys [choices dir]} (:pending-draft state)]
    (println "Choose a room to build here:")
    (doseq [[i type] (map-indexed vector choices)]
      (let [{:keys [name rarity]} (room-templates type)]
        (println (str "  " (inc i) ") " name " (" (clojure.core/name rarity) ")"))
        (println (str "       Doors: " (doors-str type dir)))))
    (println (str "Type draft 1-" (count choices)
                  ", reroll (" reroll-cost " gold, you have "
                  (get-in state [:adventurer :gold]) "), or walk away."))))

(defn status
  "Say where the adventurer is.  Give the long description on the first visit."
  [state]
  (let [location (here state)
        room (get-in state [:rooms location])
        {:keys [steps]} (:adventurer state)]
    (println (str "[Day " (:day state) " | " (plural steps "step") " left]"))
    (print (str "You are " (:title room) "."))
    (when-not (contains? (get-in state [:adventurer :seen]) location)
      (print (str " " (:desc room))))
    (println)
    (println "Doors:" (exits-str room))
    (when (:pending-draft state)
      (print-draft-choices state))
    (update-in state [:adventurer :seen] conj location)))

;; # Building rooms (drafting)

(defn spend-step
  "A successful move costs one step."
  [state]
  (update-in state [:adventurer :steps] dec))

(defn initial-contents [state type]
  (case type
    :kitchen #{(rand-nth [:apple :banana :orange])}
    :nook #{:egg}
    :throne-room #{:blue-crown}
    :grue-pen #{:safe}
    :antechamber #{(stand-items (min 3 (:stand-keys state)))}
    #{}))

(defn make-room
  "Build a new room of `type`, entered by walking `dir` out of room `from`.
  Its entry door leads back to `from`; its other doors start unexplored."
  [state type from dir]
  (let [{:keys [title desc hint doors]} (room-templates type)
        entry (opposite dir)
        exits (for [d doors :when (not= d entry)] [d :unexplored])]
    (cond-> {:type type
             :title title
             :desc (if hint (str desc "  " hint) desc)
             :dir (into {entry from} exits)
             :contents (initial-contents state type)}
      (= type :parlor) (assoc :puzzle {:boxes #{:brass :silver :oak}
                                       :answer :silver
                                       :status :unsolved}))))

(defn fits?
  "Can a room of `type` be built through a door facing `dir`?"
  [type dir]
  (let [doors (get-in room-templates [type :doors])]
    (or (empty? doors) (contains? doors (opposite dir)))))

(defn forced-room
  "A room that MUST be one of the choices for this draft, or nil."
  [state dir]
  (cond
    (and (stand-unlocked? state) (= dir :north) (not (on-map? state :white-hall)))
    :white-hall

    (and (not (stand-unlocked? state))
         (not (on-map? state :antechamber))
         (or (>= (total-keys state) 3)
             (>= (:drafts state) antechamber-after-drafts)))
    :antechamber))

(defn draft-pool
  "Room types that may be offered through a door facing `dir`."
  [state dir]
  (for [[type {:keys [rarity]}] room-templates
        :when (contains? rarity-weight rarity)
        :when (fits? type dir)
        :when (not (and (= type :antechamber)
                        (or (stand-unlocked? state) (on-map? state :antechamber))))]
    type))

(defn draft-choices
  "Pick up to 3 different room types for the door `dir` of room `from`."
  [state from dir]
  (if (and (= :white-hall (get-in state [:rooms from :type])) (= dir :north))
    [:throne-room]
    (let [weighted (mapcat #(repeat (rarity-weight (get-in room-templates [% :rarity])) %)
                           (draft-pool state dir))
          picks (take 3 (distinct (shuffle weighted)))
          forced (forced-room state dir)]
      (if (and forced (not (some #{forced} picks)))
        (vec (shuffle (cons forced (take 2 picks))))
        (vec picks)))))

(defn start-draft [state dir]
  (let [from (here state)
        choices (draft-choices state from dir)]
    (when (= choices [:throne-room])
      (println (str "The far door of the White Hall is taller than any other in the mansion.  "
                    "Behind it you sense only one room, and it has been waiting for you.")))
    (when (= :white-hall (forced-room state dir))
      (println "A cold, bright draft comes from beyond this door.  The White Hall must lie through here."))
    (println "The door opens onto bare stone.  This room hasn't been built yet.")
    (assoc state :pending-draft {:from from :dir dir :choices choices})))

(defn draft
  "Build choice number n of the pending draft and walk into it."
  [state n]
  (let [{:keys [from dir choices]} (:pending-draft state)
        type (when (and (integer? n) (<= 1 n (count choices))) (choices (dec n)))]
    (cond
      (nil? (:pending-draft state))
      (do (println "There's no door being drafted right now.  Walk through an unexplored door first.") state)

      (nil? type)
      (do (println (str "Pick a number from 1 to " (count choices) ".")) state)

      (and (= type :throne-room) (< (get-in state [:adventurer :gems]) throne-cost))
      (do (println (str "Five empty gem settings ring the throne room door.  You need " throne-cost
                        " gems to enter; you have " (get-in state [:adventurer :gems]) "."))
          state)

      :else
      (let [id (if (#{:white-hall :throne-room} type)
                 type
                 (keyword (str (name type) "-" (:next-id state))))
            state (if (= type :throne-room)
                    (do (println (str "You press " throne-cost " gems into the settings, and the door swings open."))
                        (update-in state [:adventurer :gems] - throne-cost))
                    state)]
        (when (= type :white-hall)
          (println "The hall unrolls before you, white and silent.  The throne is close now."))
        (-> state
            (assoc-in [:rooms id] (make-room state type from dir))
            (assoc-in [:rooms from :dir dir] id)
            (update :next-id inc)
            (update :drafts inc)
            (assoc :pending-draft nil)
            (assoc-in [:adventurer :location] id)
            spend-step)))))

(defn reroll [state]
  (let [{:keys [from dir choices]} (:pending-draft state)
        gold (get-in state [:adventurer :gold])]
    (cond
      (nil? choices)
      (do (println "There's nothing to reroll.") state)

      (= choices [:throne-room])
      (do (println "There is only one room beyond this door.") state)

      (< gold reroll-cost)
      (do (println "You don't have enough gold to reroll.") state)

      :else
      (let [state (update-in state [:adventurer :gold] - reroll-cost)
            state (assoc-in state [:pending-draft :choices] (draft-choices state from dir))]
        (println (str "You spend " reroll-cost " gold.  The rooms shift."))
        (print-draft-choices state)
        state))))

;; # Movement and looking

(defn go
  "Move in direction dir.  An unexplored door starts a draft."
  [state dir]
  (let [state (assoc state :pending-draft nil)   ; walking away cancels a draft
        dest (get-in state [:rooms (here state) :dir dir])]
    (cond
      (nil? dest)
      (do (println "You can't go that way.") state)

      (= dest :unexplored)
      (start-draft state dir)

      :else
      (-> state
          (assoc-in [:adventurer :location] dest)
          spend-step))))

(defn look
  "Print the long description of the current room."
  [state]
  (let [room (current-room state)]
    (println (:desc room))
    (println "Doors:" (exits-str room))
    (when (seq (:contents room))
      (println "You see:" (str/join ", " (map #(item-name state %) (:contents room)))))
    state))

(defn inventory
  "List what the adventurer is carrying."
  [state]
  (let [{:keys [inventory gold gems keys]} (:adventurer state)
        counts (amounts-str {:gold gold :gems gems :keys (count keys)})]
    (println "You have:" (if (str/blank? counts) "no gold, gems or keys" counts))
    (when (seq inventory)
      (println "You are carrying:" (str/join ", " (map #(item-name state %) inventory))))
    (println (str "The stand holds " (:stand-keys state) "/3 keys."))
    state))

(defn steps [state]
  (println (str "You have " (plural (get-in state [:adventurer :steps]) "step")
                " left today (day " (:day state) ")."))
  state)

;; # Items

(defn take-item
  "Move an item from the current room into the inventory."
  [state item]
  (let [location (here state)
        contents (get-in state [:rooms location :contents])]
    (cond
      (nil? item)
      (do (println "Take what?") state)

      (not (contains? contents item))
      (do (println (str "There is no " (name item) " here."
                        (when (#{:gem :gold :key} item) "  (Try: interact)")))
          state)

      (get-in state [:items item :fixed])
      (do (println "That's not going anywhere.") state)

      (contains? (get-in state [:adventurer :inventory]) item)
      (do (println "You already have one of those.") state)

      (= item :blue-crown)
      (do (println "You lift the blue crown and set it on your head.  It fits perfectly.")
          (println)
          (println "Welcome home.")
          (println)
          (println "*** You are the heir of the mansion.  You win! ***")
          (-> state
              (update-in [:rooms location :contents] disj item)
              (update-in [:adventurer :inventory] conj item)
              (assoc :done true :won true)))

      :else
      (do (println "Taken:" (item-name state item))
          (-> state
              (update-in [:rooms location :contents] disj item)
              (update-in [:adventurer :inventory] conj item))))))

(defn drop-item
  "Move an item from the inventory into the current room."
  [state item]
  (let [location (here state)]
    (if (contains? (get-in state [:adventurer :inventory]) item)
      (do (println "Dropped:" (item-name state item))
          (-> state
              (update-in [:adventurer :inventory] disj item)
              (update-in [:rooms location :contents] conj item)))
      (do (println (str "You aren't carrying " (if item (name item) "that") "."))
          state))))

(defn examine
  "Print an item's long description, if it is in the room or inventory."
  [state item]
  (let [here-items (:contents (current-room state))
        {:keys [inventory gold gems keys]} (:adventurer state)
        have? (or (contains? here-items item)
                  (contains? inventory item)
                  (and (= item :gold) (pos? gold))
                  (and (= item :gem) (pos? gems))
                  (and (= item :key) (seq keys))
                  ;; "examine stand" works whatever state the stand is in
                  (and (= item :empty-stand) (some (set stand-items) here-items)))]
    (cond
      (and (= item :empty-stand) have?)
      (println (get-in state [:items (some (set stand-items) here-items) :desc]))

      have?
      (println (get-in state [:items item :desc]))

      :else
      (println "You don't see" (if item (name item) "that") "here."))
    state))

(defn eat [state item]
  (if (and (contains? (get-in state [:adventurer :inventory]) item)
           (contains? food-steps item))
    (let [n (food-steps item)]
      (println (str "You eat " (item-name state item) ".  +" (plural n "step") "."))
      (-> state
          (update-in [:adventurer :inventory] disj item)
          (update-in [:adventurer :steps] + n)))
    (do (println "You don't have anything like that to eat.") state)))

;; # Interacting with rooms

(defn give-reward
  "Hand out a room's :reward (once per room type per day)."
  [state type]
  (let [{:keys [reward reward-text]} (room-templates type)
        key? (and (:key reward) (key-available? state type))
        gains {:gold (:gold reward 0) :gems (:gems reward 0)
               :steps (:steps reward 0) :keys (if key? 1 0)}
        found (amounts-str gains)]
    (println reward-text)
    (when (and (:key reward) (not key?))
      (println "The place where a key once rested is empty."))
    (println (if (str/blank? found) "You find nothing new." (str "You found " found ".")))
    (-> state
        (update :interacted conj type)
        (update-in [:adventurer :gold] + (:gold gains))
        (update-in [:adventurer :gems] + (:gems gains))
        (update-in [:adventurer :steps] + (:steps gains))
        (cond-> key? (update-in [:adventurer :keys] conj type)))))

(defn interact
  "Trigger the current room's event."
  [state]
  (let [type (current-type state)]
    (case type
      :library (println "The librarian's sign suggests:" (rand-nth books))
      :weight-room (println "You lift some weights.  You feel stronger.")
      :security-room (println "The note on the desk reads: 4721.")
      :grue-pen (println "The safe has a four-digit keypad.  (Try: guess <code>)")
      :parlor (println "Three boxes: brass, silver, and oak.  (Try: open <color> box)")
      :kitchen (println "There might be fruit on the counter.  (Try: look, then take <fruit>)")
      :shop (println "For sale: gem (3 gold), master key (6 gold).  (Try: buy gem)")
      :dining-hall (println "Menu: fried egg 3, apple 2, banana 2, orange 2, fish 4 gold.  (Try: buy fish)")
      :coat-check (let [{:keys [gold gems]} (:coat-check state)]
                    (println (str "Stored here: " gold " gold, " (plural gems "gem")
                                  ".  (Try: store gold 3, withdraw gems 1)")))
      :antechamber (println (str "The stand holds " (:stand-keys state) "/3 keys.  (Try: use key)"))
      :white-hall (println "The hall is empty.  Its far door is to the north.")
      :throne-room (println "The blue crown rests on the throne.  (Try: take blue crown)")
      (cond
        (nil? (get-in room-templates [type :reward]))
        (println "There's nothing special to do here.")

        (contains? (:interacted state) type)
        (println "You've already searched this kind of room today.")

        :else nil))
    (if (and (get-in room-templates [type :reward])
             (not (contains? (:interacted state) type)))
      (give-reward state type)
      state)))

(defn open-box
  "Open one of the boxes in the parlor.  The right box pays out; a wrong box
  seals the puzzle so it can't be retried today."
  [state box]
  (let [location (here state)
        puzzle (get-in state [:rooms location :puzzle])]
    (cond
      (nil? puzzle)
      (do (println "There's nothing like that to open here.") state)

      (not (contains? (:boxes puzzle) box))
      (do (println "There is no" (name box) "box.") state)

      (or (not= :unsolved (:status puzzle)) (contains? (:interacted state) :parlor))
      (do (println "The boxes are sealed shut now.") state)

      (= box (:answer puzzle))
      (do (println "The" (name box) "box clicks open.  Inside are 1 gold and 1 gem!")
          (-> state
              (assoc-in [:rooms location :puzzle :status] :solved)
              (update :interacted conj :parlor)
              (update-in [:adventurer :gold] inc)
              (update-in [:adventurer :gems] inc)))

      :else
      (do (println "The" (name box) "box is empty.  With a click, the other lids lock tight.")
          (-> state
              (assoc-in [:rooms location :puzzle :status] :failed)
              (update :interacted conj :parlor))))))

(defn open-thing [state words]
  (match (vec (remove #{:the} words))
    [color :box] (open-box state color)
    [:safe] (do (println "The safe has a keypad.  (Try: guess <code>)") state)
    [color] (open-box state color)
    :else (do (println "Open what?") state)))

(defn guess [state code]
  (cond
    (not= :grue-pen (current-type state))
    (do (println "There's no keypad here.") state)

    (contains? (:interacted state) :grue-pen)
    (do (println "The safe hangs open and empty.") state)

    (= code safe-code)
    (do (println "The safe opens and you find a gem and 2 gold, and a little note that says:")
        (println "  \"You are loved, hope you have a good day.\"")
        (-> state
            (update :interacted conj :grue-pen)
            (update-in [:adventurer :gems] inc)
            (update-in [:adventurer :gold] + 2)))

    :else
    (do (println "The keypad buzzes.  Wrong code.") state)))

(defn use-key
  "Put one key into the Antechamber's stand.  The stand transforms
  :empty-stand -> :stand-1 -> :stand-2 -> :unlocked-stand."
  [state]
  (let [keys (get-in state [:adventurer :keys])
        n (:stand-keys state)
        location (here state)]
    (cond
      (not= :antechamber (current-type state))
      (do (println "There's no keyhole here.  The Antechamber's stand needs your keys.") state)

      (stand-unlocked? state)
      (do (println "All three keyholes are already filled.") state)

      (empty? keys)
      (do (println "You don't have a key.") state)

      :else
      (let [source (peek keys)
            n2 (inc n)]
        (if (= n2 3)
          (println (str "You turn the last key.  You hear gears turning, a shift in the mansion that fills you "
                        "with an unmistakable certainty.  You must pass the White Hall and find the throne."))
          (println (str "You turn the key.  You hear a deep rumbling in the mansion and a gear click into place.  "
                        n2 "/3")))
        (-> state
            (update-in [:adventurer :keys] pop)
            (assoc :stand-keys n2)
            (cond-> (contains? key-rooms source) (update :spent-key-rooms conj source))
            (update-in [:rooms location :contents] disj (stand-items n))
            (update-in [:rooms location :contents] conj (stand-items n2)))))))

(defn use-item [state words]
  (case (words->item words)
    (:key :master-key) (use-key state)
    (if (contains? food-steps (words->item words))
      (eat state (words->item words))
      (do (println "You can't use that here.") state))))

;; # Buying and storing

(defn buy [state words]
  (let [type (current-type state)
        item (words->item words)
        item (if (and (= type :shop) (= item :key)) :master-key item)
        menu (prices type)
        price (get menu item)
        gold (get-in state [:adventurer :gold])]
    (cond
      (nil? menu)
      (do (println "There's nothing for sale here.") state)

      (nil? price)
      (do (println (str "They don't sell that here.  For sale: "
                        (str/join ", " (for [[k p] menu] (str (name k) " (" p " gold)")))))
          state)

      (< gold price)
      (do (println (str "That costs " price " gold; you have " gold ".")) state)

      (= item :gem)
      (do (println "You buy a gem.")
          (-> state
              (update-in [:adventurer :gold] - price)
              (update-in [:adventurer :gems] inc)))

      (= item :master-key)
      (do (println "You buy the master key.  It should fit any keyhole in the stand.")
          (-> state
              (update-in [:adventurer :gold] - price)
              (update-in [:adventurer :keys] conj :master)))

      (contains? (get-in state [:adventurer :inventory]) item)
      (do (println "You're already carrying one of those.  Eat it first.") state)

      :else
      (do (println "You buy" (str (item-name state item) "."))
          (-> state
              (update-in [:adventurer :gold] - price)
              (update-in [:adventurer :inventory] conj item))))))

(defn parse-amount
  "Read [:gold 3], [3 :gold] or [:gold] (= all) into [what amount-or-nil]."
  [args]
  (let [n (first (filter integer? args))
        what (get item-aliases (first (filter keyword? args)) (first (filter keyword? args)))
        what ({:gold :gold :gem :gems} what)]
    [what n]))

(defn move-coins
  "Move gold or gems between the adventurer and the coat check.
  direction is :store or :withdraw."
  [state direction args]
  (let [[what n] (parse-amount args)
        [from to] (if (= direction :store)
                    [[:adventurer what] [:coat-check what]]
                    [[:coat-check what] [:adventurer what]])
        available (when what (get-in state from))
        n (or n available)]
    (cond
      (not= :coat-check (current-type state))
      (do (println "You can only do that in the Coat Check.") state)

      (nil? what)
      (do (println "Store or withdraw what?  (Try: store gold 3, withdraw gems)") state)

      (or (neg? n) (> n available) (zero? n))
      (do (println (str "You can't " (name direction) " that many; there are " available ".")) state)

      :else
      (do (println (str (if (= direction :store) "Stored " "Withdrew ")
                        n " " (if (= what :gold) "gold" (if (= n 1) "gem" "gems")) "."))
          (-> state
              (update-in from - n)
              (update-in to + n))))))

;; # Days

(defn new-day
  "Reset the mansion for a new day.  Coat check savings, keys in the stand,
  and spent key rooms carry over; everything else starts fresh."
  [state]
  (println)
  (println (str "=== Day " (inc (:day state)) " ==="))
  (println "You wake up in the foyer.  The mansion has rearranged itself overnight.")
  (merge init-state
         (select-keys state [:stand-keys :spent-key-rooms :coat-check])
         {:day (inc (:day state))
          :adventurer (assoc init-adventurer :tick (get-in state [:adventurer :tick]))}))

(defn unexplored-doors? [state]
  (some #(= :unexplored %) (mapcat (comp vals :dir) (vals (:rooms state)))))

(defn end-of-turn
  "Called after every command: end the day if it's over."
  [state]
  (cond
    (:done state) state

    (:sleep state)
    (do (println "You curl up in an armchair and close your eyes.") (new-day state))

    (<= (get-in state [:adventurer :steps]) 0)
    (do (println "Your legs give out.  You're out of steps for today.") (new-day state))

    (and (not (unexplored-doors? state)) (nil? (:pending-draft state)))
    (do (println "Every door in the mansion is open.  There's nowhere left to go today.") (new-day state))

    :else state))

(defn quit [state]
  (println "Goodbye!")
  (assoc state :done true))

(defn help [state]
  (println (str/join "\n"
                     ["Commands:"
                      "  n/s/e/w, north..., go north   move (unexplored doors start a draft)"
                      "  draft 1/2/3, reroll           choose a room / reroll for 1 gold"
                      "  look, examine <item>          look around / at something"
                      "  i, inventory, steps           what you have / steps left"
                      "  take <item>, pick up <item>, drop <item>, eat <food>"
                      "  interact                      do the room's thing"
                      "  use key                       (Antechamber) put a key in the stand"
                      "  buy <thing>                   (Shop, Dining Hall)"
                      "  store/withdraw gold|gems <n>  (Coat Check)"
                      "  open <color> box, guess <code>, lift"
                      "  sleep                         end the day early"
                      "  quit"]))
  state)

;; # Dispatch

(defn respond
  "Given a state and a canonicalized command, carry it out and return the new state."
  [state command]
  (match command
    [(:or :n :north)]          (go state :north)
    [:go (:or :n :north)]      (go state :north)
    [(:or :s :south)]          (go state :south)
    [:go (:or :s :south)]      (go state :south)
    [(:or :e :east)]           (go state :east)
    [:go (:or :e :east)]       (go state :east)
    [(:or :w :west)]           (go state :west)
    [:go (:or :w :west)]       (go state :west)
    [:draft n]                 (draft state n)
    [:reroll]                  (reroll state)
    [(:or :look :l)]           (look state)
    [(:or :i :inventory)]      (inventory state)
    [:steps]                   (steps state)
    [:take & words]            (take-item state (words->item words))
    [:get & words]             (take-item state (words->item words))
    [:pick :up & words]        (take-item state (words->item words))
    [:drop & words]            (drop-item state (words->item words))
    [(:or :examine :x) & words] (examine state (words->item words))
    [:look :at & words]        (examine state (words->item words))
    [:eat & words]             (eat state (words->item words))
    [:use & words]             (use-item state words)
    [:interact]                (interact state)
    [:search]                  (interact state)
    [:open & words]            (open-thing state words)
    [:guess code]              (guess state code)
    [:enter code]              (guess state code)
    [:buy & words]             (buy state words)
    [:store & args]            (move-coins state :store args)
    [:withdraw & args]         (move-coins state :withdraw args)
    [:lift]                    (do (println "You lift some weights.  You feel stronger.") state)
    [:sleep]                   (assoc state :sleep true)
    [:help]                    (help state)
    [:quit]                    (quit state)
    :else                      (do (println "Command not recognized.  (Type help for commands.)") state)))

;; # Main loop

(defn show-status?
  "Should the status (day, steps, room, doors) be printed after this turn?
  Only when the player changed rooms, a new day started, or a new draft
  began.  (A reroll keeps the same door, so it doesn't count; it prints
  its own new choices.)"
  [old new]
  (let [door (fn [s] (select-keys (:pending-draft s) [:from :dir]))]
    (or (not= (here old) (here new))
        (not= (:day old) (:day new))
        (and (:pending-draft new) (not= (door old) (door new))))))

(defn -main
  "Initialize the adventure.  Run with `clojure -M:run`."
  [& args]
  (println "You have inherited... almost.  The will says the mansion is yours if you can find the throne")
  (println "and claim the blue crown.  The rooms change every day.  Type help for commands.")
  (println)
  (loop [state (status init-state)]
    (println "What do you want to do?")
    (print "> ")
    (flush)
    (let [line (read-line)]
      (if (nil? line)                   ; end of input (Ctrl+D)
        (quit state)
        (let [new-state (respond state (canonicalize line))]
          (when-not (:done new-state)
            (let [next-state (-> new-state
                                 (update-in [:adventurer :tick] inc)
                                 end-of-turn)]
              (recur (if (show-status? state next-state)
                       (status next-state)
                       next-state)))))))))
