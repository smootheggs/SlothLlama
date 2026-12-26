"""Learn › Code's Python lessons: one per concept in build_pack.CONCEPTS, in the same order.

Data only, written by hand. build_lessons.py turns it into learn-code/python/LESSONS.json, and
on the way runs every snippet to prove what the lesson says about it: an example prints its
output, a prediction's answer is what the code really prints, the lines-in-order solution passes
its check (and every other order that also passes is accepted), a distractor fails it, a bug
fails its check and its fix passes. Outputs must be the same on every Python from 3.10 on: no
printed sets of strings, nothing timed, nothing random.

Each lesson:
  idea      the concept in two or three sentences
  example   a worked example: code, what it prints, and steps (line numbers, a label, a note)
            ("before": optional older code that must print the same, for refactoring)
  predict   code to run in your head; output is the exact text it prints
  parsons   the right lines in order (text without indent, indent in levels of 4 spaces), one
            or two distractors (each fails when it takes the place of line instead_of), and a
            check that the finished function passes
  diagnose  code with one wrong line (1-based), the fixed line, and a check
  cards     recall cards, phrased to make you retrieve: predict, spot the bug, or write it
"""
from textwrap import dedent


def c(text: str) -> str:
    """A snippet as written below, without the indent of this file and the first new line."""
    return dedent(text).strip("\n")


LESSONS = [
    {
        "concept": "functions",
        "idea": "A function takes inputs (its parameters), does some work and hands back one value with "
                "`return`. A parameter can have a default, used when the caller leaves it out. A function "
                "that ends without `return` gives back `None`.",
        "example": {
            "code": c("""
                def tip(bill, pct=15):
                    amount = bill * pct / 100
                    return round(amount, 2)

                print(tip(80))
                print(tip(80, 20))
            """),
            "output": "12.0\n16.0",
            "steps": [
                {"lines": [1], "label": "Name it and list what it takes",
                 "note": "`pct=15` is a default: used when the caller leaves it out."},
                {"lines": [2], "label": "Work out the answer",
                 "note": "`amount` is local: it exists only while the call runs."},
                {"lines": [3], "label": "Hand it back",
                 "note": "Without `return`, the call would give back `None`."},
                {"lines": [5, 6], "label": "Call it",
                 "note": "`tip(80)` uses the default; `tip(80, 20)` passes its own percentage."},
            ],
        },
        "predict": [
            {"code": c("""
                def tip(bill, pct=15):
                    return round(bill * pct / 100, 2)

                print(tip(pct=10, bill=50))
             """), "output": "5.0",
             "why": "Arguments passed by name can come in any order."},
            {"code": c("""
                def shout(word):
                    print(word.upper())

                result = shout("hi")
                print(result)
             """), "output": "HI\nNone",
             "why": "`shout` prints, but it never returns anything, so `result` is `None`."},
            {"code": c("""
                def sign(n):
                    if n > 0:
                        return "positive"
                    elif n < 0:
                        return "negative"
                    return "zero"

                print(sign(-3), sign(0))
             """), "output": "negative zero",
             "why": "The first `return` reached ends the call; `print` puts a space between its values."},
        ],
        "parsons": {
            "task": "Write `grade(score)`: \"A\" from 90, \"B\" from 80, otherwise \"C\".",
            "lines": [
                {"text": "def grade(score):", "indent": 0},
                {"text": "if score >= 90:", "indent": 1},
                {"text": "return \"A\"", "indent": 2},
                {"text": "if score >= 80:", "indent": 1},
                {"text": "return \"B\"", "indent": 2},
                {"text": "return \"C\"", "indent": 1},
            ],
            "distractors": [
                {"text": "if score > 90:", "indent": 1, "instead_of": 1,
                 "why": "`>` leaves out 90 itself, which should be an A."},
            ],
            "why": "The highest bar is checked first: a score of 95 is also >= 80, so the order of the checks matters.",
            "check": c("""
                assert grade(95) == "A" and grade(90) == "A"
                assert grade(85) == "B" and grade(80) == "B"
                assert grade(50) == "C"
            """),
        },
        "diagnose": {
            "task": "`average` should give the mean of a list of numbers. Tap the line that's wrong.",
            "code": c("""
                def average(numbers):
                    total = 0
                    for n in numbers:
                        total += n
                        return total / len(numbers)
            """),
            "line": 5,
            "fix": "    return total / len(numbers)",
            "why": "The `return` is indented into the loop, so the function hands back after the first number. "
                   "One level less and it runs once the loop has finished.",
            "check": "assert average([2, 4, 6]) == 4",
        },
        "cards": [
            {"id": "py-fn-1", "kind": "recall", "front": "What does a function give back when it ends without a `return`?",
             "back": "`None`."},
            {"id": "py-fn-2", "kind": "predict", "front": "What does this print?",
             "code": "def f(x, y=2):\n    return x * y\n\nprint(f(3), f(3, 3))", "back": "`6 9`: the default is used only when `y` is left out."},
            {"id": "py-fn-3", "kind": "bug", "front": "Why does this give back after the first number?",
             "code": "for n in numbers:\n    total += n\n    return total / len(numbers)",
             "back": "The `return` is inside the loop. Dedent it so it runs after the loop."},
            {"id": "py-fn-4", "kind": "produce",
             "front": "Write the first line of `greet`, taking `name` and an optional `greeting` that defaults to \"Hello\".",
             "back": "`def greet(name, greeting=\"Hello\"):`"},
        ],
    },
    {
        "concept": "strings",
        "idea": "A string is a sequence of characters: you can index it, slice it and loop over it. Strings "
                "never change: methods like `.upper()` give back a new string, which you keep by assigning it.",
        "example": {
            "code": c("""
                word = "Python"
                print(word[0], word[-1])
                print(word[1:4])
                print(word[::-1])
                print(word.lower().count("o"))
            """),
            "output": "P n\nyth\nnohtyP\n1",
            "steps": [
                {"lines": [1], "label": "Name a string", "note": "Quotes make a string; `word` names it."},
                {"lines": [2], "label": "Index it", "note": "From 0 at the start, or from -1 at the end."},
                {"lines": [3], "label": "Slice it", "note": "From the start index up to, not including, the stop."},
                {"lines": [4], "label": "Step backwards", "note": "A step of -1 walks the string in reverse."},
                {"lines": [5], "label": "Chain methods", "note": "Each method gives a new string, so you can call the next on it."},
            ],
        },
        "predict": [
            {"code": c("""
                s = "banana"
                print(s.find("an"), s.count("a"))
             """), "output": "1 3",
             "why": "`find` gives the index of the first match; `count` counts them all."},
            {"code": c("""
                name = "ada"
                name.upper()
                print(name)
             """), "output": "ada",
             "why": "Strings never change. `upper()` made a new string, and nothing kept it."},
            {"code": c("""
                print("-".join(["a", "b", "c"]))
                print("a,b,,c".split(","))
             """), "output": "a-b-c\n['a', 'b', '', 'c']",
             "why": "`join` glues a list with the string between; `split` keeps the empty piece between two commas."},
        ],
        "parsons": {
            "task": "Write `is_palindrome(text)`: True when its letters read the same both ways, ignoring case, spaces and punctuation.",
            "lines": [
                {"text": "def is_palindrome(text):", "indent": 0},
                {"text": "letters = \"\"", "indent": 1},
                {"text": "for ch in text.lower():", "indent": 1},
                {"text": "if ch.isalpha():", "indent": 2},
                {"text": "letters += ch", "indent": 3},
                {"text": "return letters == letters[::-1]", "indent": 1},
            ],
            "distractors": [
                {"text": "letters = ch", "indent": 3, "instead_of": 4,
                 "why": "That keeps only the last letter. `+=` adds each one to what's there."},
            ],
            "why": "Build the cleaned-up string first, then compare it with its reverse.",
            "check": c("""
                assert is_palindrome("Never odd or even")
                assert is_palindrome("A man, a plan, a canal: Panama")
                assert not is_palindrome("Python")
            """),
        },
        "diagnose": {
            "task": "`initials` should give \"GBH\" for \"grace brewster hopper\". Tap the line that's wrong.",
            "code": c("""
                def initials(name):
                    result = ""
                    for part in name.split():
                        result + part[0].upper()
                    return result
            """),
            "line": 4,
            "fix": "        result += part[0].upper()",
            "why": "`result + ...` makes a new string and throws it away. `+=` keeps it in `result`.",
            "check": "assert initials(\"grace brewster hopper\") == \"GBH\"",
        },
        "cards": [
            {"id": "py-str-1", "kind": "predict", "front": "What does this give?", "code": "\"abc\"[::-1]", "back": "`'cba'`"},
            {"id": "py-str-2", "kind": "predict", "front": "What does this print?", "code": "s = \"hi\"\ns.upper()\nprint(s)",
             "back": "`hi`: strings don't change. Keep the result: `s = s.upper()`."},
            {"id": "py-str-3", "kind": "produce", "front": "Write the last three characters of a string `s`.", "back": "`s[-3:]`"},
            {"id": "py-str-4", "kind": "bug", "front": "Why does `result` stay empty?",
             "code": "for ch in text:\n    result + ch", "back": "`result + ch` builds a new string and drops it. Use `result += ch`."},
        ],
    },
    {
        "concept": "lists",
        "idea": "A list holds items in order and can change: append, index, slice and loop over it. "
                "Two names can point at the same list, so a change through one shows through the other.",
        "example": {
            "code": c("""
                scores = [70, 85, 90]
                scores.append(60)
                print(len(scores), scores[-1])
                best = sorted(scores, reverse=True)[:2]
                print(best)
                print([s for s in scores if s >= 80])
            """),
            "output": "4 60\n[90, 85]\n[85, 90]",
            "steps": [
                {"lines": [1], "label": "Make a list", "note": "Square brackets, items in order."},
                {"lines": [2], "label": "Change it in place", "note": "`append` adds to the end of this same list."},
                {"lines": [3], "label": "Measure and index", "note": "`len` counts the items; -1 is the last."},
                {"lines": [4, 5], "label": "A sorted copy, sliced", "note": "`sorted` gives a new list; `[:2]` keeps the first two."},
                {"lines": [6], "label": "Filter with a comprehension", "note": "A new list of the items that pass the `if`."},
            ],
        },
        "predict": [
            {"code": c("""
                a = [1, 2, 3]
                b = a
                b.append(4)
                print(a)
             """), "output": "[1, 2, 3, 4]",
             "why": "`b = a` doesn't copy: both names point at one list."},
            {"code": c("""
                nums = [3, 1, 2]
                print(nums.sort())
                print(nums)
             """), "output": "None\n[1, 2, 3]",
             "why": "`sort()` sorts the list in place and returns `None`."},
            {"code": "print([n * n for n in range(1, 5) if n % 2 == 0])", "output": "[4, 16]",
             "why": "`range(1, 5)` is 1 to 4; only 2 and 4 are even, squared."},
        ],
        "parsons": {
            "task": "Write `running_totals(numbers)`: [1, 2, 3] gives [1, 3, 6].",
            "lines": [
                {"text": "def running_totals(numbers):", "indent": 0},
                {"text": "totals = []", "indent": 1},
                {"text": "total = 0", "indent": 1},
                {"text": "for n in numbers:", "indent": 1},
                {"text": "total += n", "indent": 2},
                {"text": "totals.append(total)", "indent": 2},
                {"text": "return totals", "indent": 1},
            ],
            "distractors": [
                {"text": "totals.append(n)", "indent": 2, "instead_of": 5,
                 "why": "That copies the numbers. The running total is `total`."},
            ],
            "why": "Set up both names before the loop; inside it, add first, then record.",
            "check": c("""
                assert running_totals([1, 2, 3]) == [1, 3, 6]
                assert running_totals([]) == []
                assert running_totals([5]) == [5]
            """),
        },
        "diagnose": {
            "task": "`middle` should give the middle item of a list with an odd length. Tap the line that's wrong.",
            "code": c("""
                def middle(items):
                    mid = len(items) / 2
                    return items[mid]
            """),
            "line": 2,
            "fix": "    mid = len(items) // 2",
            "why": "`/` always gives a float, and a list index must be an int. `//` divides and rounds down.",
            "check": "assert middle([1, 2, 3]) == 2 and middle([\"a\"]) == \"a\"",
        },
        "cards": [
            {"id": "py-list-1", "kind": "predict", "front": "What is `a` now?", "code": "a = [1]\nb = a\nb.append(2)",
             "back": "`[1, 2]`: `a` and `b` name the same list. Copy with `b = a.copy()`."},
            {"id": "py-list-2", "kind": "recall", "front": "What does `nums.sort()` return?",
             "back": "`None`: it sorts `nums` in place. `sorted(nums)` returns a new list."},
            {"id": "py-list-3", "kind": "produce", "front": "Write the squares of 0 to 4 as a list, in one expression.",
             "back": "`[n * n for n in range(5)]`"},
            {"id": "py-list-4", "kind": "bug", "front": "Why does this raise TypeError?", "code": "items[len(items) / 2]",
             "back": "`/` gives a float. Use `//` for an int index."},
        ],
    },
    {
        "concept": "dicts",
        "idea": "A dict maps keys to values: look one up by its key, add or change one with `d[key] = value`, "
                "and loop over `.items()` for both. A set holds each item once and answers \"is it in?\" fast.",
        "example": {
            "code": c("""
                stock = {"apple": 3, "pear": 0}
                stock["fig"] = 5
                stock["apple"] += 1
                print(stock.get("kiwi", 0))
                for fruit, count in stock.items():
                    if count:
                        print(fruit, count)
                print(len(set("mississippi")))
            """),
            "output": "0\napple 4\nfig 5\n4",
            "steps": [
                {"lines": [1], "label": "Make a dict", "note": "Each key, a colon, its value."},
                {"lines": [2, 3], "label": "Add and change", "note": "Assigning to a key adds it, or replaces its value."},
                {"lines": [4], "label": "Look up safely", "note": "`get` gives the default instead of raising KeyError."},
                {"lines": [5, 6, 7], "label": "Loop over pairs", "note": "`items()` gives (key, value); a count of 0 is false, so pear is skipped."},
                {"lines": [8], "label": "Unique items with a set", "note": "m, i, s and p: four different letters."},
            ],
        },
        "predict": [
            {"code": c("""
                counts = {}
                for w in "a b a c a".split():
                    counts[w] = counts.get(w, 0) + 1
                print(counts)
             """), "output": "{'a': 3, 'b': 1, 'c': 1}",
             "why": "Each word starts from 0 with `get`; a dict keeps keys in the order they were added."},
            {"code": c("""
                d = {"x": 1}
                print("x" in d, 1 in d)
             """), "output": "True False",
             "why": "`in` looks at a dict's keys, not its values."},
            {"code": c("""
                a = {1, 2, 3}
                b = {2, 3, 4}
                print(sorted(a & b), sorted(a | b))
             """), "output": "[2, 3] [1, 2, 3, 4]",
             "why": "`&` keeps what's in both; `|` what's in either."},
        ],
        "parsons": {
            "task": "Write `group_by_length(words)`: [\"hi\", \"yo\", \"hey\"] gives {2: [\"hi\", \"yo\"], 3: [\"hey\"]}.",
            "lines": [
                {"text": "def group_by_length(words):", "indent": 0},
                {"text": "groups = {}", "indent": 1},
                {"text": "for word in words:", "indent": 1},
                {"text": "key = len(word)", "indent": 2},
                {"text": "groups.setdefault(key, []).append(word)", "indent": 2},
                {"text": "return groups", "indent": 1},
            ],
            "distractors": [
                {"text": "groups[key] = [word]", "indent": 2, "instead_of": 4,
                 "why": "That replaces the list each time, so only the last word of each length is kept."},
            ],
            "why": "`setdefault` gives the list already there, or puts an empty one in first.",
            "check": c("""
                assert group_by_length(["hi", "yo", "hey"]) == {2: ["hi", "yo"], 3: ["hey"]}
                assert group_by_length([]) == {}
            """),
        },
        "diagnose": {
            "task": "`total_price` should add up the price of each item in the cart. Tap the line that's wrong.",
            "code": c("""
                def total_price(cart, prices):
                    total = 0
                    for item in cart:
                        total += prices[cart]
                    return total
            """),
            "line": 4,
            "fix": "        total += prices[item]",
            "why": "It looks up the whole cart (a list) instead of the item. A list can't be a dict key, so it raises TypeError.",
            "check": "assert total_price([\"tea\", \"jam\"], {\"tea\": 2, \"jam\": 3}) == 5",
        },
        "cards": [
            {"id": "py-dict-1", "kind": "predict", "front": "What does this print?", "code": "d = {\"x\": 1}\nprint(1 in d)",
             "back": "`False`: `in` checks keys. Use `1 in d.values()`."},
            {"id": "py-dict-2", "kind": "produce", "front": "Inside a loop over `words`, write the line that counts each word in `counts`.",
             "back": "`counts[w] = counts.get(w, 0) + 1`"},
            {"id": "py-dict-3", "kind": "recall", "front": "Why use a set to check membership in a big collection?",
             "back": "A set finds an item in about the same time however big it is; a list checks item by item."},
            {"id": "py-dict-4", "kind": "recall", "front": "What does `d[\"missing\"]` do, and what's the safe way?",
             "back": "It raises KeyError. `d.get(\"missing\", default)` gives the default instead."},
        ],
    },
    {
        "concept": "errors",
        "idea": "Bad input should fail loudly and clearly: check it and `raise ValueError` with a message that "
                "says what was wrong. Catch only the errors you expect, with `try` and `except`, where you can "
                "actually do something about them.",
        "example": {
            "code": c("""
                def parse_age(text):
                    if not text.strip().isdigit():
                        raise ValueError(f"not a whole number: {text!r}")
                    return int(text)

                try:
                    parse_age("forty")
                except ValueError as err:
                    print("refused:", err)
                print(parse_age(" 42 "))
            """),
            "output": "refused: not a whole number: 'forty'\n42",
            "steps": [
                {"lines": [2, 3], "label": "Check, then raise", "note": "A clear message names the bad input (`!r` shows it in quotes)."},
                {"lines": [4], "label": "The good path", "note": "Past the check, the input is known to be digits."},
                {"lines": [6, 7, 8, 9], "label": "Catch what you expect", "note": "Only ValueError: any other mistake still shows."},
                {"lines": [10], "label": "Good input goes through", "note": "`int` ignores the spaces around a number."},
            ],
        },
        "predict": [
            {"code": c("""
                try:
                    print(int("7") + 1)
                    print(int("x"))
                    print("after")
                except ValueError:
                    print("caught")
             """), "output": "8\ncaught",
             "why": "The error jumps straight to `except`: the rest of the `try` doesn't run."},
            {"code": c("""
                def check(n):
                    if n < 0:
                        raise ValueError("negative")
                    return n

                try:
                    check(-1)
                except ValueError as e:
                    print(e)
                finally:
                    print("done")
             """), "output": "negative\ndone",
             "why": "Printing the error prints its message; `finally` runs either way."},
            {"code": c("""
                nums = {"a": 1}
                try:
                    nums["b"]
                except KeyError as e:
                    print("missing", e)
             """), "output": "missing 'b'",
             "why": "A missing key raises KeyError, whose message is the key in quotes."},
        ],
        "parsons": {
            "task": "Write `parse_score(text)`: a whole number from 0 to 100, or a ValueError that says what's wrong.",
            "lines": [
                {"text": "def parse_score(text):", "indent": 0},
                {"text": "try:", "indent": 1},
                {"text": "value = int(text)", "indent": 2},
                {"text": "except ValueError:", "indent": 1},
                {"text": "raise ValueError(\"score must be a number\") from None", "indent": 2},
                {"text": "if not 0 <= value <= 100:", "indent": 1},
                {"text": "raise ValueError(\"score must be 0 to 100\")", "indent": 2},
                {"text": "return value", "indent": 1},
            ],
            "distractors": [
                {"text": "return 0", "indent": 2, "instead_of": 4,
                 "why": "That hides the problem: \"abc\" would quietly score 0."},
            ],
            "why": "Turn the text into a number first (a clear error if it isn't one), then check its range.",
            "check": c("""
                assert parse_score("70") == 70
                for bad, says in (("abc", "number"), ("150", "0 to 100")):
                    try:
                        parse_score(bad)
                    except ValueError as e:
                        assert says in str(e)
                    else:
                        raise AssertionError(bad)
            """),
        },
        "diagnose": {
            "task": "`first_word` should give \"\" for an empty string. Tap the line that's wrong.",
            "code": c("""
                def first_word(text):
                    try:
                        return text.split()[0]
                    except KeyError:
                        return ""
            """),
            "line": 4,
            "fix": "    except IndexError:",
            "why": "Indexing an empty list raises IndexError, not KeyError, so the `except` never catches it.",
            "check": "assert first_word(\"\") == \"\" and first_word(\"hi there\") == \"hi\"",
        },
        "cards": [
            {"id": "py-err-1", "kind": "recall", "front": "Which error does `int(\"abc\")` raise?", "back": "ValueError."},
            {"id": "py-err-2", "kind": "recall", "front": "Why not write a bare `except:`?",
             "back": "It also catches mistakes you didn't expect, even Ctrl-C, and hides bugs. Catch the specific error."},
            {"id": "py-err-3", "kind": "produce", "front": "Reject a negative `n` with a clear error.",
             "back": "`if n < 0:`\n`    raise ValueError(\"n must not be negative\")`"},
            {"id": "py-err-4", "kind": "recall", "front": "Which error does `[][0]` raise?", "back": "IndexError."},
        ],
    },
    {
        "concept": "classes",
        "idea": "A class bundles data with the functions that work on it. `__init__` sets up each new object's "
                "attributes on `self`; every method takes `self` first. `__repr__` decides how an object prints.",
        "example": {
            "code": c("""
                class Counter:
                    def __init__(self, start=0):
                        self.value = start

                    def add(self, n=1):
                        self.value += n
                        return self

                    def __repr__(self):
                        return f"Counter({self.value})"

                c = Counter()
                c.add().add(5)
                print(c, c.value)
            """),
            "output": "Counter(6) 6",
            "steps": [
                {"lines": [1], "label": "Name the class", "note": "Its name is also how you make one: `Counter()`."},
                {"lines": [2, 3], "label": "Set up each object", "note": "`self.value` belongs to this object only."},
                {"lines": [5, 6, 7], "label": "A method", "note": "It changes `self`, and returns it so calls can be chained."},
                {"lines": [9, 10], "label": "How it prints", "note": "`print` uses `__repr__` when there's no `__str__`."},
                {"lines": [12, 13, 14], "label": "Use it", "note": "0, plus 1, plus 5."},
            ],
        },
        "predict": [
            {"code": c("""
                class Dog:
                    sound = "woof"

                    def speak(self):
                        return self.sound

                a = Dog()
                b = Dog()
                b.sound = "yip"
                print(a.speak(), b.speak())
             """), "output": "woof yip",
             "why": "`sound` is shared by the class until `b` gets an attribute of its own."},
            {"code": c("""
                class Box:
                    def __init__(self, items=None):
                        self.items = items if items is not None else []

                x = Box()
                y = Box()
                x.items.append(1)
                print(y.items)
             """), "output": "[]",
             "why": "Each Box makes its own new list, so `y` doesn't see `x`'s item."},
            {"code": c("""
                class P:
                    def __init__(self, x):
                        self.x = x

                    def __eq__(self, other):
                        return self.x == other.x

                print(P(1) == P(1), P(1) is P(1))
             """), "output": "True False",
             "why": "`==` asks `__eq__`; `is` asks whether it's the very same object, and these are two."},
        ],
        "parsons": {
            "task": "Write `Account`: it starts at 0, and `deposit(amount)` adds a positive amount or raises ValueError.",
            "lines": [
                {"text": "class Account:", "indent": 0},
                {"text": "def __init__(self):", "indent": 1},
                {"text": "self.balance = 0", "indent": 2},
                {"text": "def deposit(self, amount):", "indent": 1},
                {"text": "if amount <= 0:", "indent": 2},
                {"text": "raise ValueError(\"amount must be positive\")", "indent": 3},
                {"text": "self.balance += amount", "indent": 2},
            ],
            "distractors": [
                {"text": "balance += amount", "indent": 2, "instead_of": 6,
                 "why": "Without `self.` it's a local name that doesn't exist yet: the object's balance never changes."},
            ],
            "why": "Methods sit one level inside the class; their bodies one more. The two methods can come in either order.",
            "check": c("""
                a = Account()
                a.deposit(5)
                a.deposit(2)
                assert a.balance == 7
                for bad in (0, -3):
                    try:
                        a.deposit(bad)
                    except ValueError:
                        pass
                    else:
                        raise AssertionError(f"{bad} accepted")
                assert a.balance == 7, "a refused deposit changed the balance"
            """),
        },
        "diagnose": {
            "task": "`Stack.push` should add an item for `pop` to take back. Tap the line that's wrong.",
            "code": c("""
                class Stack:
                    def __init__(self):
                        self.items = []

                    def push(self, item):
                        items.append(item)

                    def pop(self):
                        return self.items.pop()
            """),
            "line": 6,
            "fix": "        self.items.append(item)",
            "why": "Inside a method, the object's attributes are reached through `self`. Plain `items` is a NameError.",
            "check": c("""
                s = Stack()
                s.push(1)
                s.push(2)
                assert s.pop() == 2 and s.pop() == 1
            """),
        },
        "cards": [
            {"id": "py-cls-1", "kind": "recall", "front": "What is `self` in a method?",
             "back": "The object the method was called on: `c.add()` passes `c` as `self`."},
            {"id": "py-cls-2", "kind": "bug", "front": "Why do all the objects share one list?",
             "code": "def __init__(self, items=[]):\n    self.items = items",
             "back": "The default `[]` is made once, for every call. Default to `None` and make a new list inside."},
            {"id": "py-cls-3", "kind": "produce", "front": "Write `__repr__` for a class `Point` with `x` and `y`.",
             "back": "`def __repr__(self):`\n`    return f\"Point({self.x}, {self.y})\"`"},
            {"id": "py-cls-4", "kind": "recall", "front": "`==` or `is` for two objects: what does each ask?",
             "back": "`==`: are they equal (`__eq__`)? `is`: are they the same object?"},
        ],
    },
    {
        "concept": "state",
        "idea": "Recursion solves a problem by solving a smaller copy of it. Every recursive function needs a "
                "base case that stops, and each call must get closer to it. A stack (a list you push onto and "
                "pop from) keeps track of what's still open.",
        "example": {
            "code": c("""
                def depth(items):
                    if not isinstance(items, list):
                        return 0
                    if not items:
                        return 1
                    return 1 + max(depth(x) for x in items)

                print(depth(5), depth([]), depth([1, [2, [3]]]))
            """),
            "output": "0 1 3",
            "steps": [
                {"lines": [2, 3], "label": "Base case: not a list", "note": "A plain value has no depth: stop here."},
                {"lines": [4, 5], "label": "Base case: an empty list", "note": "One level, nothing inside."},
                {"lines": [6], "label": "The smaller copies", "note": "This level, plus the deepest of the items inside."},
                {"lines": [8], "label": "Call it", "note": "[1, [2, [3]]]: three lists, one inside the next."},
            ],
        },
        "predict": [
            {"code": c("""
                def count_down(n):
                    if n == 0:
                        return "go"
                    return str(n) + " " + count_down(n - 1)

                print(count_down(3))
             """), "output": "3 2 1 go",
             "why": "Each call adds its number in front of what the smaller call gives back."},
            {"code": c("""
                stack = []
                for ch in "(()":
                    if ch == "(":
                        stack.append(ch)
                    else:
                        stack.pop()
                print(len(stack))
             """), "output": "1",
             "why": "Two opened, one closed: one is still open."},
            {"code": c("""
                def total(nums):
                    if not nums:
                        return 0
                    return nums[0] + total(nums[1:])

                print(total([4, 5, 6]))
             """), "output": "15",
             "why": "4 + (5 + (6 + 0))."},
        ],
        "parsons": {
            "task": "Write `power(base, exp)` for a whole `exp` of 0 or more, halving `exp` each call.",
            "lines": [
                {"text": "def power(base, exp):", "indent": 0},
                {"text": "if exp == 0:", "indent": 1},
                {"text": "return 1", "indent": 2},
                {"text": "half = power(base, exp // 2)", "indent": 1},
                {"text": "if exp % 2 == 0:", "indent": 1},
                {"text": "return half * half", "indent": 2},
                {"text": "return half * half * base", "indent": 1},
            ],
            "distractors": [
                {"text": "half = power(base, exp - 1)", "indent": 1, "instead_of": 3,
                 "why": "That's one less, not half: squaring it gives far too big a number."},
            ],
            "why": "The base case comes first, or the calls never stop.",
            "check": c("""
                assert power(2, 10) == 1024
                assert power(3, 0) == 1
                assert power(5, 3) == 125
            """),
        },
        "diagnose": {
            "task": "`factorial(0)` should be 1, like `factorial(1)`. Tap the line that's wrong.",
            "code": c("""
                def factorial(n):
                    if n == 1:
                        return 1
                    return n * factorial(n - 1)
            """),
            "line": 2,
            "fix": "    if n <= 1:",
            "why": "From 0 the calls go -1, -2… and never reach 1, until Python stops them with RecursionError.",
            "check": "assert factorial(0) == 1 and factorial(5) == 120",
        },
        "cards": [
            {"id": "py-rec-1", "kind": "recall", "front": "What does every recursive function need?",
             "back": "A base case that returns without recursing, and each call moving closer to it."},
            {"id": "py-rec-2", "kind": "recall", "front": "How does a stack check that brackets match?",
             "back": "Push each opener; on a closer, pop and check it's the right kind. Balanced if the stack ends empty."},
            {"id": "py-rec-3", "kind": "produce", "front": "Write the base case for summing a list `nums` recursively.",
             "back": "`if not nums:`\n`    return 0`"},
            {"id": "py-rec-4", "kind": "bug", "front": "What goes wrong with `factorial(0)`?",
             "code": "def factorial(n):\n    if n == 1:\n        return 1\n    return n * factorial(n - 1)",
             "back": "It never reaches 1 and recurses until RecursionError. Use `n <= 1`."},
        ],
    },
    {
        "concept": "refactoring",
        "idea": "Refactoring changes how code is written without changing what it does: the tests stay green "
                "the whole time. Name things for what they mean, say a difference once instead of copying "
                "the code around it, and return early instead of nesting.",
        "example": {
            "before": c("""
                def shipping(w, e):
                    if w > 0:
                        if e:
                            return 12 + w * 2
                        else:
                            return 5 + w * 2
                    else:
                        raise ValueError("weight must be positive")

                print(shipping(3, False), shipping(3, True))
            """),
            "code": c("""
                def shipping(weight, express):
                    if weight <= 0:
                        raise ValueError("weight must be positive")
                    rate = 12 if express else 5
                    return rate + weight * 2

                print(shipping(3, False), shipping(3, True))
            """),
            "output": "11 18",
            "steps": [
                {"lines": [1], "label": "Names that say what they are", "note": "`weight` and `express`, not `w` and `e`."},
                {"lines": [2, 3], "label": "A guard clause", "note": "Bad input is refused first, so the rest needs no `else`."},
                {"lines": [4], "label": "Say the difference once", "note": "Only the rate differs; a conditional expression names it."},
                {"lines": [5], "label": "One formula", "note": "Not two copies that could drift apart."},
                {"lines": [7], "label": "Same answers", "note": "The code before the change printed exactly this too."},
            ],
        },
        "predict": [
            {"code": c("""
                def label(n):
                    return "even" if n % 2 == 0 else "odd"

                print([label(n) for n in range(3)])
             """), "output": "['even', 'odd', 'even']",
             "why": "0, 1 and 2: a conditional expression picks one of two values."},
            {"code": c("""
                def area(w, h=None):
                    h = w if h is None else h
                    return w * h

                print(area(3), area(3, 4))
             """), "output": "9 12",
             "why": "With no height, it's a square."},
            {"code": c("""
                from dataclasses import dataclass

                @dataclass
                class Point:
                    x: int
                    y: int = 0

                print(Point(1), Point(1) == Point(1, 0))
             """), "output": "Point(x=1, y=0) True",
             "why": "`@dataclass` writes `__init__`, `__repr__` and `__eq__` from the fields."},
        ],
        "parsons": {
            "task": "Write `discount(price, member)` with guard clauses: refuse a negative price, members get 10% off.",
            "lines": [
                {"text": "def discount(price, member):", "indent": 0},
                {"text": "if price < 0:", "indent": 1},
                {"text": "raise ValueError(\"price must not be negative\")", "indent": 2},
                {"text": "if not member:", "indent": 1},
                {"text": "return price", "indent": 2},
                {"text": "return round(price * 0.9, 2)", "indent": 1},
            ],
            "distractors": [
                {"text": "if member:", "indent": 1, "instead_of": 3,
                 "why": "That sends members out at full price."},
            ],
            "why": "Refuse bad input before anything else, then handle the simple case and return early.",
            "check": c("""
                assert discount(100, True) == 90.0
                assert discount(100, False) == 100
                try:
                    discount(-1, False)
                except ValueError:
                    pass
                else:
                    raise AssertionError("negative price accepted")
            """),
        },
        "diagnose": {
            "task": "`clamp` should keep `value` between `low` and `high`. A copy-paste slipped in. Tap the line that's wrong.",
            "code": c("""
                def clamp(value, low, high):
                    if value < low:
                        return low
                    if value > high:
                        return low
                    return value
            """),
            "line": 5,
            "fix": "        return high",
            "why": "The second check was copied from the first and kept its `low`.",
            "check": "assert clamp(5, 0, 3) == 3 and clamp(-1, 0, 3) == 0 and clamp(2, 0, 3) == 2",
        },
        "cards": [
            {"id": "py-ref-1", "kind": "recall", "front": "What must stay the same while you refactor?",
             "back": "What the code does: the tests pass before, during and after."},
            {"id": "py-ref-2", "kind": "produce", "front": "Write a guard clause that refuses an empty list `items`.",
             "back": "`if not items:`\n`    raise ValueError(\"items must not be empty\")`"},
            {"id": "py-ref-3", "kind": "produce", "front": "Write this as one line.", "code": "if ok:\n    x = \"yes\"\nelse:\n    x = \"no\"",
             "back": "`x = \"yes\" if ok else \"no\"`"},
            {"id": "py-ref-4", "kind": "recall", "front": "What does `@dataclass` write for you?",
             "back": "`__init__`, `__repr__` and `__eq__`, from the class's annotated fields."},
        ],
    },
    {
        "concept": "programs",
        "idea": "A program reads input, turns it into data, works on the data and formats the output. Keep those "
                "apart: parse into plain lists and dicts first, then compute, then print. Text from outside is "
                "never trusted: check it as you parse it.",
        "example": {
            "code": c("""
                import json

                raw = '{"name": "Ada", "scores": [90, 85]}'
                data = json.loads(raw)
                average = sum(data["scores"]) / len(data["scores"])
                print(f"{data['name']:<6}|{average:>6.1f}")
                print(json.dumps({"ok": True}))
            """),
            "output": "Ada   |  87.5\n{\"ok\": true}",
            "steps": [
                {"lines": [3, 4], "label": "Parse the input", "note": "JSON text becomes dicts, lists, numbers and strings."},
                {"lines": [5], "label": "Compute on plain data", "note": "No text handling here, just numbers."},
                {"lines": [6], "label": "Format the output", "note": "`<6` pads to 6 on the right, `>6` on the left, `.1f` one decimal."},
                {"lines": [7], "label": "Back to text", "note": "`dumps` writes JSON: Python's True becomes true."},
            ],
        },
        "predict": [
            {"code": c("""
                lines = "b,2\\na,1\\n".splitlines()
                rows = [line.split(",") for line in lines]
                rows.sort()
                print(rows[0])
             """), "output": "['a', '1']",
             "why": "Lists sort by their first item, then the next: \"a\" comes before \"b\"."},
            {"code": "print(f\"{'x':>3}|{7:03}|{3.14159:.2f}\")", "output": "  x|007|3.14",
             "why": "`>3` right-aligns in 3, `03` pads with zeros, `.2f` keeps two decimals."},
            {"code": c("""
                import json
                print(json.loads("[1, 2.5, null, true]"))
             """), "output": "[1, 2.5, None, True]",
             "why": "JSON's null and true become Python's None and True."},
        ],
        "parsons": {
            "task": "Write `parse(text)`: lines like \"ada: 3\" become {\"ada\": 3}; blank lines are skipped.",
            "lines": [
                {"text": "def parse(text):", "indent": 0},
                {"text": "scores = {}", "indent": 1},
                {"text": "for line in text.splitlines():", "indent": 1},
                {"text": "if not line.strip():", "indent": 2},
                {"text": "continue", "indent": 3},
                {"text": "name, score = line.split(\":\")", "indent": 2},
                {"text": "scores[name.strip()] = int(score)", "indent": 2},
                {"text": "return scores", "indent": 1},
            ],
            "distractors": [
                {"text": "break", "indent": 3, "instead_of": 4,
                 "why": "`break` stops at the first blank line; `continue` skips just that line."},
            ],
            "why": "Skip what isn't data, split each line into its parts, convert, store.",
            "check": "assert parse(\"ada: 3\\n\\nbob:4\\n\") == {\"ada\": 3, \"bob\": 4}",
        },
        "diagnose": {
            "task": "`total_points` should add the points in lines like \"ada,2\". Tap the line that's wrong.",
            "code": c("""
                def total_points(lines):
                    total = 0
                    for line in lines:
                        name, points = line.split(",")
                        total += points
                    return total
            """),
            "line": 5,
            "fix": "        total += int(points)",
            "why": "What `split` gives back is text. Adding text to a number raises TypeError: convert it with `int` first.",
            "check": "assert total_points([\"a,2\", \"b,3\"]) == 5",
        },
        "cards": [
            {"id": "py-prog-1", "kind": "recall", "front": "`json.loads` or `json.dumps`: which does what?",
             "back": "`loads` turns JSON text into Python data; `dumps` turns data into JSON text."},
            {"id": "py-prog-2", "kind": "predict", "front": "What does this give?", "code": "f\"{7:03}\"",
             "back": "`'007'`: a width of 3, padded with zeros."},
            {"id": "py-prog-3", "kind": "recall", "front": "Why parse input into plain data before working on it?",
             "back": "Each part can be checked and tested on its own, and bad input is caught in one place."},
            {"id": "py-prog-4", "kind": "bug", "front": "Which error, and why?", "code": "name, points = line.split(\",\")\ntotal += points",
             "back": "TypeError: `points` is text. Convert it: `int(points)`."},
        ],
    },
]
