#!/usr/bin/env python3
"""Checks finished stories and adds them to the edition.

    python3 scripts/edition/publish.py --check story.md [story.md ...]
    python3 scripts/edition/publish.py --covers DIR story.md [story.md ...]

A story is a Markdown file with a header (see docs/NEWSROOM.md). Nothing is written unless every
story passes. The checks catch what a tired editor misses: thin sources, stale news, a story we
have already told, a missing cover. They do not judge whether a story is true or worth reading.
"""
import argparse
from datetime import date, datetime, timedelta, timezone
import importlib.util
import json
from pathlib import Path
import re
import subprocess
import sys
from urllib.parse import urlsplit

ROOT = Path(__file__).resolve().parents[2]
POSTS = ROOT / "content/posts.json"
ARCHIVE = ROOT / "content/archive"
MEDIA = ROOT / "content/media"
RAW = "https://raw.githubusercontent.com/Caceras/ai-news-kotlin/main/content/media/"
TIMELY = {"NEWS", "BREAKING", "RELEASE", "COMPANY", "RUMOUR", "BENCHMARK", "EVALUATION"}
FRESH_DAYS = 3
WORDS = (600, 1500)
KEEP = 120
COVER = (1600, 1000)
CREDIT = "Picture made with AI for AI Brief"
STOP = set("""a about after again all also an and any are as at be because been before being between both but by can could did do does
for from had has have he her his how if in into is it its just like made make makes may more most much new no not now of off on one only
or other our out over said say says she should so some still such than that the their them then there these they this those through to
too under up use used uses using very was way we were what when where which while who why will with without would year years you your
first last two three people company companies ai model models""".split())

spec = importlib.util.spec_from_file_location("publisher", ROOT / "scripts/publish-post.py")
publisher = importlib.util.module_from_spec(spec)
spec.loader.exec_module(publisher)


class Rejected(ValueError):
    pass


def need(condition, message):
    if not condition:
        raise Rejected(message)


def words(text):
    """The distinctive words of a text, lightly stemmed so that 'stolen code' and 'codes stolen' meet."""
    found = re.findall(r"[a-z0-9][a-z0-9.+-]*[a-z0-9]|[a-z0-9]", text.lower().replace("’", "'").replace("'s", ""))
    return {re.sub(r"(ing|ed|es|s)$", "", w) if len(w) > 5 and w.isalpha() else w for w in found if w not in STOP and len(w) > 1}


def plain(url):
    parts = urlsplit(url)
    return f"{parts.scheme}://{parts.netloc.lower().removeprefix('www.')}{parts.path.rstrip('/')}"


def outlet(url):
    return ".".join(urlsplit(url).netloc.lower().split(".")[-3 if url.count(".co.uk") or url.count(".gov.") else -2:])


def body_of(post):
    return " ".join(b.get("text", "") or " ".join(b.get("items", [])) for b in post["blocks"] if b["type"] != "link")


def history(document=None):
    """Everything ever published, withdrawn stories included, so an old story is not told twice."""
    document = document or json.loads(POSTS.read_text())
    posts = list(document["posts"])
    for path in sorted(ARCHIVE.glob("*.json")):
        posts += json.loads(path.read_text())
    return [dict(id=p["id"], title=p["title"], date=p["publishedAt"],
                 urls=[b["url"].split("?")[0].rstrip("/") for b in p["blocks"] if b["type"] == "link"],
                 entities=set(p.get("entities", [])), withdrawn=p.get("withdrawn", False),
                 words=words(p["title"] + " " + p["summary"]), text=words(body_of(p))) for p in posts]


def alike(story, other):
    """0 to 1: how much of the shorter story's distinctive vocabulary the other one shares."""
    head = len(story["words"] & other["words"]) / max(1, min(len(story["words"]), len(other["words"])))
    text = len(story["text"] & other["text"]) / max(1, min(len(story["text"]), len(other["text"])))
    return head, text


def repeated(story, past, now):
    for other in past:
        age = now - datetime.fromisoformat(other["date"].replace("Z", "+00:00"))
        head, text = alike(story, other)
        same_event = age < timedelta(days=10) and (
            len(story["links"] & set(other["urls"])) >= 2
            or (len(story["entities"] & other["entities"]) >= 3 and head >= 0.2))
        if same_event or head >= 0.6 or text >= 0.62 or (head >= 0.4 and text >= 0.42 and age < timedelta(days=21)):
            return other
    return None


def parse(path):
    raw = Path(path).read_text()
    match = re.fullmatch(r"---\n(.*?)\n---\n(.*?)\nSources:\n(.*)", raw.strip() + "\n", re.S)
    need(match, "Needs a header between --- lines, the text, then 'Sources:'")
    head = {}
    for line in match[1].splitlines():
        key, _, value = line.partition(":")
        need(value.strip(), f"Empty header line: {line}")
        head[key.strip()] = value.strip()
    sources = []
    for line in match[3].strip().splitlines():
        parts = [p.strip() for p in line.removeprefix("- ").split(" | ")]
        need(len(parts) == 3, f"A source is 'Label | link | date': {line}")
        sources.append(dict(text=parts[0], url=publisher.https_url(parts[1]), date=date.fromisoformat(parts[2])))
    return head, match[2].strip(), sources


def check(path, now, past, authors, known):
    head, text, sources = parse(path)
    missing = [k for k in ("slug", "title", "summary", "author", "format", "category", "entities", "event", "cover") if k not in head]
    need(not missing, "Header lacks " + ", ".join(missing))
    need(head["author"] in authors, f"Unknown author {head['author']}. Choose from {', '.join(authors)}")
    need(re.fullmatch(r"[a-z0-9-]{4,60}", head["slug"]), "Slug: lowercase letters, numbers and dashes")
    everything = " ".join([head["title"], head["summary"], text])
    need("—" not in everything, "No em dashes")
    need(len(head["title"]) <= 90, "Headline over 90 characters")
    count = len(re.findall(r"\w[\w'’-]*", text))
    need(WORDS[0] <= count <= WORDS[1], f"{count} words; write {WORDS[0]} to {WORDS[1]}")
    need(len(re.findall(r"^## ", text, re.M)) >= 3, "Use at least three headings so the story can be scanned")
    need(all(len(p.split()) <= 110 for p in text.split("\n\n")), "A paragraph is over 110 words")
    for quote in re.findall(r"[“\"]([^”\"]+)[”\"]", text):
        need(len(quote.split()) < 15, f"Quote too long: {quote[:60]}")
    need(len(sources) >= 2, "Use at least two sources")
    outlets = {outlet(s["url"]) for s in sources}
    timely = head["format"] in TIMELY
    need(len(outlets) >= 2, "Sources must come from at least two places")
    need(len({plain(s["url"]) for s in sources}) == len(sources), "The same source is listed twice")
    event = date.fromisoformat(head["event"])
    need(event <= now.date(), "The event is in the future")
    if timely:
        need(now.date() - event <= timedelta(days=FRESH_DAYS), f"Old news: it happened {event}")
        need(any(now.date() - s["date"] <= timedelta(days=FRESH_DAYS) for s in sources), "No source from the last few days")
    entities = [e.strip() for e in head["entities"].split(",") if e.strip()]
    unknown = [e for e in entities if e not in known and not e.startswith("model/")]
    need(not unknown, "Add these to content/entities.json first, or drop them: " + ", ".join(unknown))
    need(2 <= len(entities) <= 8, "Link the story to two to eight directory entries")
    story = dict(words=words(head["title"] + " " + head["summary"]), text=words(text), entities=set(entities),
                 links={s["url"].split("?")[0].rstrip("/") for s in sources})
    twin = None if head.get("follows") else repeated(story, [p for p in past if p["id"] != head.get("replaces")], now)
    need(not twin, f"Too close to '{twin and twin['title']}' ({twin and twin['date'][:10]}). If there is real news, "
                   "write about what changed and add 'follows: <id>' to the header")
    blocks = publisher.body_blocks(re.sub(r"^\*(Disclosure: .*)\*$", r"\1", text, flags=re.M))
    blocks.append({"type": "heading", "text": "Sources"})
    blocks += [{"type": "link", "text": s["text"], "url": s["url"]} for s in sources]
    post = dict(id=f"{now:%Y-%m-%d}-{head['slug']}", publishedAt=publisher.iso(now), format=head["format"], title=head["title"],
                summary=head["summary"], category=head["category"], author=authors[head["author"]]["name"], authorId=head["author"],
                imageUrl=f"{RAW}{now:%Y-%m-%d}-{head['slug']}.webp", imageCredit=head.get("credit", CREDIT), entities=entities,
                blocks=blocks)
    # The app sets a logo before every company it knows in a headline. This is the one for older versions
    # and for a name the app does not know yet, so the headline has to say the name.
    mark = next((known[e]["logo"] for e in entities if e in known and known[e].get("logo") and known[e].get("name", e) in head["title"]), None)
    if mark:
        post["mark"] = mark
    if head["format"] == "REVIEW":
        post["rating"] = int(head.get("rating", 0))
    return post, story, head["cover"], count


def bold(post):
    """**Words** stay in the text: the app draws them bold. Nothing else of Markdown may be left over."""
    for block in post["blocks"]:
        for text in [block.get("text", "")] + block.get("items", []):
            need(not re.search(r"\[[^\]]+\]\(|^#|(?<!\*)\*(?!\*)", text), f"Leftover formatting: {text[:60]}")
            need(text.count("**") % 2 == 0, f"Unclosed bold: {text[:60]}")


def picture(folder, name):
    for suffix in (".webp", ".png", ".jpg", ".jpeg"):
        path = Path(name) if Path(name).is_absolute() else Path(folder or ".") / (name if Path(name).suffix else name + suffix)
        if path.exists():
            return path
    raise Rejected(f"Cover {name} not found")


def fingerprint(image):
    """Sixty-four brighter-or-darker bits. Two covers that nearly match are the same picture."""
    small = image.convert("L").resize((9, 8))
    data = list(small.tobytes())
    return sum((data[y * 9 + x] > data[y * 9 + x + 1]) << (y * 8 + x) for y in range(8) for x in range(8))


def cover(path, seen):
    from PIL import Image, ImageOps
    with Image.open(path) as source:
        image = ImageOps.exif_transpose(source).convert("RGB")
    need(image.width >= 1200 and image.height >= 750, f"Cover {path.name} is only {image.width} by {image.height}")
    image = ImageOps.fit(image, COVER, Image.Resampling.LANCZOS)
    mark = fingerprint(image)
    twin = next((name for name, other in seen.items() if bin(mark ^ other).count("1") <= 6), None)
    need(not twin, f"Cover {path.name} looks like {twin}")
    seen[path.name] = mark
    return image


def covers_seen():
    from PIL import Image
    seen = {}
    for path in sorted(MEDIA.glob("20*.webp"), reverse=True)[:120]:
        with Image.open(path) as image:
            seen[path.name] = fingerprint(image)
    return seen


def retire(document):
    """Moves the oldest daily stories out of the feed. They stay in the archive and in the history."""
    daily = [p for p in document["posts"] if p.get("authorId") and p["id"] >= "2026-12-31"]
    extra = sorted(daily, key=lambda p: p["publishedAt"])[:max(0, len(document["posts"]) - KEEP)]
    if extra:
        archive(extra)
        gone = {p["id"] for p in extra}
        document["posts"] = [p for p in document["posts"] if p["id"] not in gone]


def archive(posts):
    ARCHIVE.mkdir(exist_ok=True)
    for month in {p["publishedAt"][:7] for p in posts}:
        path = ARCHIVE / f"{month}.json"
        kept = json.loads(path.read_text()) if path.exists() else []
        known = {p["id"] for p in kept}
        kept += [p for p in posts if p["publishedAt"][:7] == month and p["id"] not in known]
        path.write_text(json.dumps(kept, ensure_ascii=False, indent=1) + "\n")


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("stories", nargs="+")
    parser.add_argument("--check", action="store_true", help="check only, write nothing")
    parser.add_argument("--covers", help="folder with the covers named in the headers")
    args = parser.parse_args()
    now = datetime.now(timezone.utc).replace(microsecond=0)
    document = json.loads(POSTS.read_text())
    authors = {a["id"]: a for a in json.loads((ROOT / "content/authors.json").read_text())}
    known = {e["id"]: e for e in json.loads((ROOT / "content/entities.json").read_text())}
    past, posts, images, failed = history(document), [], [], False
    seen = {} if args.check and not args.covers else covers_seen()
    for index, path in enumerate(args.stories):
        try:
            # The first story named leads the page, so it gets the latest minute.
            post, story, picked, count = check(path, now - timedelta(minutes=index), past, authors, known)
            bold(post)
            need(all(p["id"] != post["id"] for p in document["posts"]), "Already in the edition")
            if not args.check or args.covers:
                images.append((post["id"], cover(picture(args.covers, picked), seen)))
            past.append(dict(story, id=post["id"], title=post["title"], date=post["publishedAt"], urls=story["links"],
                             withdrawn=False))
            posts.append(post)
            print(f"ok   {Path(path).name}: {count} words, {post['author']}")
        except (Rejected, ValueError) as error:
            failed = True
            print(f"STOP {Path(path).name}: {error}")
    if failed:
        raise SystemExit("Nothing was published. Fix the stories above and run again.")
    if args.check:
        return
    document["posts"] = sorted(posts + document["posts"], key=lambda p: p["publishedAt"], reverse=True)
    retire(document)
    publisher.validate(document)
    MEDIA.mkdir(exist_ok=True)
    for name, image in images:
        image.save(MEDIA / f"{name}.webp", quality=80, method=6)
    publisher.write(document)
    subprocess.run([sys.executable, str(ROOT / "scripts/update-extras.py"), "--local"], check=True)
    print(f"Published {len(posts)} stories. Commit content/ and push to main.")


if __name__ == "__main__":
    main()
