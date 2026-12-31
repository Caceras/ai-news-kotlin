import datetime as dt
from pathlib import Path
import sys
import tempfile
import unittest

sys.path.insert(0, str(Path(__file__).parent))
import publish
from radar import entries, group

NOW = dt.datetime(2027, 1, 5, 6, tzinfo=dt.timezone.utc)
AUTHORS = {"moss": {"name": "Moss"}}
KNOWN = {"google": {"logo": "google"}, "gemini": {}}


def filler(seed, n=640):
    return " ".join(f"{seed}{chr(97 + i % 26)}{chr(97 + i // 26 % 26)}" for i in range(n))


def story(**change):
    head = dict(slug="a-story", title="Researchers teach a kettle to whistle", summary="It took a week.", author="moss",
                format="NEWS", category="RESEARCH", entities="google, gemini", event="2027-01-04", cover="kettle")
    head.update({k: v for k, v in change.items() if k in head or k == "follows"})
    seed = change.get("seed", "kettle").split()
    parts = [filler(change.get("seed", "kettle") + str(i), 100) for i in range(7)]
    text = change.get("text") or "\n\n".join(f"## Part {i}\n\n{p}" if i < 3 else p for i, p in enumerate(parts))
    sources = change.get("sources", "- A | https://a.com/x | 2027-01-04\n- B | https://b.org/y | 2027-01-04")
    return "---\n" + "\n".join(f"{k}: {v}" for k, v in head.items()) + f"\n---\n{text}\n\nSources:\n{sources}\n"


def check(raw, past=()):
    with tempfile.NamedTemporaryFile("w", suffix=".md") as file:
        file.write(raw)
        file.flush()
        return publish.check(file.name, NOW, list(past), AUTHORS, KNOWN)


class Checks(unittest.TestCase):
    def refuse(self, reason, raw, past=()):
        with self.assertRaisesRegex(ValueError, reason):
            check(raw, past)

    def test_a_good_story_becomes_a_post(self):
        post, _, cover, count = check(story())
        self.assertEqual(post["id"], "2027-01-05-a-story")
        self.assertEqual((post["author"], post["authorId"], cover), ("Moss", "moss", "kettle"))
        self.assertEqual(sum(b["type"] == "link" for b in post["blocks"]), 2)
        publish.publisher.validate(dict(version=1, posts=[post]))

    def test_old_news_is_refused_but_a_guide_may_be_timeless(self):
        self.refuse("Old news", story(event="2026-12-28"))
        check(story(event="2026-12-01", format="GUIDE"))
        self.refuse("future", story(event="2027-01-09"))
        self.refuse("last few days", story(sources="- A | https://a.com/x | 2026-11-04\n- B | https://b.org/y | 2026-11-04"))

    def test_thin_or_unreadable_stories_are_refused(self):
        self.refuse("words; write", story(text="## A\n\nShort.\n\n## B\n\nShort.\n\n## C\n\nShort."))
        self.refuse("two places", story(sources="- A | https://a.com/x | 2027-01-04\n- B | https://www.a.com/y | 2027-01-04"))
        self.refuse("em dash", story(summary="It took a week — or two."))
        self.refuse("entities.json", story(entities="google, unknown-thing"))
        self.refuse("Unknown author", story(author="nobody"))

    def test_the_same_story_is_not_told_twice(self):
        _, first, _, _ = check(story())
        told = dict(first, id="x", title="Kettle", date="2027-01-04T06:00:00Z", urls=list(first["links"]))
        self.refuse("Too close", story(title="A kettle that whistles, taught by researchers", seed="other"), [told])
        self.refuse("Too close", story(title="Something else entirely", summary="No overlap here", seed="other"), [told])
        apart = dict(told, urls=[], entities={"nvidia"})
        check(story(title="Chip prices fall again", summary="Memory gets cheaper", seed="chip"), [apart])
        check(story(follows="x"), [told])

    def test_near_identical_covers_are_caught(self):
        from PIL import Image, ImageDraw
        with tempfile.TemporaryDirectory() as folder:
            for name, box in (("a", (100, 100, 900, 800)), ("b", (110, 105, 905, 805)), ("c", (900, 50, 1500, 400))):
                image = Image.linear_gradient("L").resize((1600, 1000)).convert("RGB")
                ImageDraw.Draw(image).rectangle(box, fill="white")
                image.save(Path(folder) / f"{name}.png")
            seen = {}
            publish.cover(Path(folder) / "a.png", seen)
            with self.assertRaisesRegex(ValueError, "looks like a.png"):
                publish.cover(Path(folder) / "b.png", seen)
            publish.cover(Path(folder) / "c.png", seen)


class Radar(unittest.TestCase):
    def test_reads_both_feed_formats(self):
        rss = "<rss><channel><item><title>A &amp;amp; B</title><link>https://a.com</link><pubDate>Mon, 04 Jan 2027 10:00:00 GMT</pubDate></item></channel></rss>"
        atom = '<feed xmlns="http://www.w3.org/2005/Atom"><entry><title>C</title><link href="https://c.com"/><updated>2027-01-04T10:00:00Z</updated></entry></feed>'
        self.assertEqual([e["title"] for raw in (rss, atom) for e in entries(raw)], ["A & B", "C"])

    def test_groups_reports_of_one_event(self):
        make = lambda title, hour: dict(title=title, text="", url=title, outlet=title[:3], date=NOW.replace(hour=hour))
        groups = group([make("Hackers steal Gemini Hydrogen code from Google testing cloud", 1),
                        make("Google says Gemini Hydrogen code stolen by hackers", 2), make("Suno writes an opera about penguins", 3)])
        self.assertEqual(sorted(len(g["stories"]) for g in groups), [1, 2])


if __name__ == "__main__":
    unittest.main()
