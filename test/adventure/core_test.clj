(ns adventure.core-test
  (:require [clojure.test :refer [deftest testing is]]
            [adventure.core :as a]))

;; Actions print, so most tests throw the output away with `quiet` and check
;; only the returned state.

(defmacro quiet [& body]
  `(binding [*out* (java.io.StringWriter.)] ~@body))

(defn run
  "Feed several typed commands through respond + end-of-turn."
  [state & lines]
  (quiet (reduce (fn [s line] (a/end-of-turn (a/respond s (a/canonicalize line))))
                 state lines)))

(defn with-pending
  "A state whose door `dir` out of the foyer is being drafted with `choices`."
  [state dir choices]
  (assoc state :pending-draft {:from :foyer :dir dir :choices choices}))

(deftest canonicalize-test
  (is (= [:go :north] (a/canonicalize "Go North!")))
  (is (= [:take :the :egg] (a/canonicalize "  take  the egg. ")))
  (is (= [:draft 2] (a/canonicalize "draft 2")))
  (is (= :blue-crown (a/words->item [:the :blue :crown])))
  (is (= :master-key (a/words->item [:master :key]))))

(deftest go-test
  (testing "an unexplored door starts a draft instead of moving"
    (let [s (quiet (a/go a/init-state :north))]
      (is (= :foyer (get-in s [:adventurer :location])))
      (is (= :north (get-in s [:pending-draft :dir])))
      (is (<= 1 (count (get-in s [:pending-draft :choices])) 3))))
  (testing "no exit that way"
    (is (= a/init-state (quiet (a/go a/init-state :south))))))

(deftest draft-test
  (let [s (run (with-pending a/init-state :north [:den :kitchen :nursery]) "draft 1")
        id (get-in s [:adventurer :location])]
    (testing "the new room is entered and linked both ways"
      (is (= :den (get-in s [:rooms id :type])))
      (is (= id (get-in s [:rooms :foyer :dir :north])))
      (is (= :foyer (get-in s [:rooms id :dir :south]))))
    (testing "its other doors are unexplored"
      (is (= :unexplored (get-in s [:rooms id :dir :north])))
      (is (= :unexplored (get-in s [:rooms id :dir :west]))))
    (testing "drafting costs one step"
      (is (= (dec a/steps-per-day) (get-in s [:adventurer :steps]))))))

(deftest fits-test
  (is (a/fits? :den :north))            ; den has a south door
  (is (not (a/fits? :kitchen :north)))  ; kitchen has no south door
  (is (a/fits? :nursery :east)))        ; dead ends fit anywhere

(deftest every-draft-fits
  (dotimes [_ 50]
    (doseq [dir [:north :south :east :west]]
      (let [choices (a/draft-choices a/init-state :foyer dir)]
        (is (= (count choices) (count (distinct choices))))
        (is (every? #(a/fits? % dir) choices))))))

(deftest interact-test
  (let [s (run a/init-state "interact")]
    (testing "the foyer bust gives 2 gems"
      (is (= 2 (get-in s [:adventurer :gems]))))
    (testing "only once per day"
      (is (= 2 (get-in (run s "interact") [:adventurer :gems]))))))

(deftest key-test
  (let [s (run (with-pending a/init-state :north [:sanctum]) "draft 1" "interact")]
    (is (= [:sanctum] (get-in s [:adventurer :keys])))
    (testing "a carried key returns to its room after the day resets"
      (let [s2 (quiet (a/new-day s))]
        (is (empty? (get-in s2 [:adventurer :keys])))
        (is (a/key-available? s2 :sanctum))))))

(deftest stand-test
  (let [s (-> a/init-state
              (assoc-in [:adventurer :keys] [:nook :sanctum :master])
              (with-pending :north [:antechamber]))
        s (run s "draft 1" "use key")
        room (get-in s [:adventurer :location])]
    (testing "the stand transforms as keys go in"
      (is (contains? (get-in s [:rooms room :contents]) :stand-1))
      (let [s3 (run s "use key" "use key")]
        (is (= 3 (:stand-keys s3)))
        (is (contains? (get-in s3 [:rooms room :contents]) :unlocked-stand))
        (testing "keys in the stand survive the day reset, and their rooms are spent"
          (let [s4 (quiet (a/new-day s3))]
            (is (= 3 (:stand-keys s4)))
            (is (not (a/key-available? s4 :nook)))))))))

(deftest antechamber-guarantee
  (let [s (assoc-in a/init-state [:adventurer :keys] [:nook :sanctum :master])]
    (dotimes [_ 20]
      (is (some #{:antechamber} (a/draft-choices s :foyer :north))))))

(deftest white-hall-and-throne
  (let [s (assoc a/init-state :stand-keys 3)]
    (testing "after the stand unlocks, north doors offer the White Hall"
      (is (some #{:white-hall} (a/draft-choices s :foyer :north))))
    (let [s (run (with-pending s :north [:white-hall]) "draft 1")]
      (testing "the White Hall's north door offers only the Throne Room"
        (is (= [:throne-room] (a/draft-choices s :white-hall :north))))
      (let [s (run s "n")]
        (testing "the throne room needs 5 gems"
          (is (= :white-hall (get-in (run s "draft 1") [:adventurer :location]))))
        (let [s (run (assoc-in s [:adventurer :gems] 5) "draft 1")]
          (is (= :throne-room (get-in s [:adventurer :location])))
          (is (= 0 (get-in s [:adventurer :gems])))
          (testing "taking the crown wins"
            (let [s (run s "take blue crown")]
              (is (:done s))
              (is (:won s)))))))))

(deftest shop-and-food
  (let [s (-> a/init-state
              (assoc-in [:adventurer :gold] 10)
              (with-pending :north [:dining-hall]))
        s (run s "draft 1" "buy fish" "eat fish")]
    (is (= 6 (get-in s [:adventurer :gold])))
    (is (= (+ (dec a/steps-per-day) 7) (get-in s [:adventurer :steps])))))

(deftest coat-check-survives-reset
  (let [s (-> a/init-state
              (assoc-in [:adventurer :gold] 5)
              (with-pending :north [:coat-check]))
        s (run s "draft 1" "store gold 3")
        s2 (quiet (a/new-day s))]
    (is (= 2 (get-in s [:adventurer :gold])))
    (is (= 3 (get-in s2 [:coat-check :gold])))
    (is (= 0 (get-in s2 [:adventurer :gold])))))

(deftest safe-test
  (let [s (run (with-pending a/init-state :north [:grue-pen]) "draft 1" "guess 1111" "guess 4721" "guess 4721")]
    (is (= 1 (get-in s [:adventurer :gems])))
    (is (= 2 (get-in s [:adventurer :gold])))))

(deftest day-ends
  (testing "out of steps"
    (let [s (run (assoc-in a/init-state [:adventurer :steps] 1)
                 "e" "draft 1")]
      (is (= 2 (:day s)))
      (is (= :foyer (get-in s [:adventurer :location])))))
  (testing "sleep"
    (is (= 2 (:day (run a/init-state "sleep"))))))

(deftest show-status-test
  (testing "not after a command that stays put"
    (is (not (a/show-status? a/init-state (run a/init-state "interact"))))
    (is (not (a/show-status? a/init-state (run a/init-state "i")))))
  (testing "after moving into a new room"
    (let [s (with-pending a/init-state :north [:den])]
      (is (a/show-status? s (run s "draft 1")))))
  (testing "after opening an unexplored door"
    (is (a/show-status? a/init-state (quiet (a/go a/init-state :north)))))
  (testing "after a new day"
    (is (a/show-status? a/init-state (run a/init-state "sleep")))))
