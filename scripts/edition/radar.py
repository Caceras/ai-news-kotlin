#!/usr/bin/env python3
"""What is worth writing about today? Lists recent AI stories, most covered first.

    python3 scripts/edition/radar.py [hours]

Reads public feeds, groups headlines about the same event, and marks what AI Brief has already
covered. It suggests; the writer decides. Headlines are leads and never evidence: open the sources.
"""
import concurrent.futures as futures
import datetime as dt
import html
import json
from pathlib import Path
import re
import sys
import urllib.request
import xml.etree.ElementTree as ET

sys.path.insert(0, str(Path(__file__).parent))
from publish import ROOT, history, words

FEEDS = {
    "OpenAI": "https://openai.com/news/rss.xml", "Google": "https://blog.google/technology/ai/rss/",
    "Google DeepMind": "https://deepmind.google/blog/rss.xml", "Hugging Face": "https://huggingface.co/blog/feed.xml",
    "NVIDIA": "https://blogs.nvidia.com/feed/", "The Verge": "https://www.theverge.com/rss/ai-artificial-intelligence/index.xml",
    "TechCrunch": "https://techcrunch.com/category/artificial-intelligence/feed/", "Ars Technica": "https://arstechnica.com/ai/feed/",
    "WIRED": "https://www.wired.com/feed/tag/ai/latest/rss", "The Decoder": "https://the-decoder.com/feed/",
    "MIT Technology Review": "https://www.technologyreview.com/topic/artificial-intelligence/feed",
    "The Guardian": "https://www.theguardian.com/technology/artificialintelligenceai/rss",
    "BBC": "https://feeds.bbci.co.uk/news/technology/rss.xml", "404 Media": "https://www.404media.co/rss/",
    "The Register": "https://www.theregister.com/software/ai_ml/headlines.atom",
    "Simon Willison": "https://simonwillison.net/atom/everything/", "Import AI": "https://importai.substack.com/feed",
    "Hacker News": "https://hnrss.org/newest?q=AI+OR+LLM+OR+Claude+OR+GPT+OR+Gemini&points=200&count=60",
}
ABOUT_AI = re.compile(r"\b(ai|a\.i\.|artificial intelligence|llms?|chatbots?|openai|chatgpt|gpt|gemini|claude|anthropic|"
                      r"deepmind|grok|mistral|deepseek|qwen|copilot|agents?|agentic|nvidia|robots?|neural|muse|kimi)\b", re.I)


def local(tag):
    return tag.rsplit("}", 1)[-1].lower()


def when(text):
    text = (text or "").strip()
    try:
        date = dt.datetime.fromisoformat(text.replace("Z", "+00:00"))
    except ValueError:
        from email.utils import parsedate_to_datetime
        try:
            date = parsedate_to_datetime(text)
        except (TypeError, ValueError):
            return None
    return (date if date.tzinfo else date.replace(tzinfo=dt.timezone.utc)).astimezone(dt.timezone.utc)


def entries(raw):
    for item in ET.fromstring(raw).iter():
        if local(item.tag) not in ("item", "entry"):
            continue
        found = {}
        for child in item:
            name = local(child.tag)
            value = child.get("href") if name == "link" and child.get("href") else "".join(child.itertext())
            if name in ("title", "link", "pubdate", "published", "updated", "description", "summary"):
                found.setdefault(name, value.strip())
        date = when(found.get("pubdate") or found.get("published") or found.get("updated"))
        if date and found.get("title") and found.get("link"):
            text = html.unescape(re.sub(r"<[^>]+>", " ", found.get("description") or found.get("summary") or ""))
            yield dict(title=html.unescape(found["title"]), url=found["link"], date=date, text=" ".join(text.split())[:260])


def load(feed):
    name, url = feed
    try:
        request = urllib.request.Request(url, headers={"User-Agent": "Mozilla/5.0 (compatible; AIBrief/4.0; +https://github.com/Caceras/ai-news-kotlin)"})
        with urllib.request.urlopen(request, timeout=25) as response:
            return name, [dict(e, outlet=name) for e in entries(response.read(6_000_000))]
    except Exception as error:
        return name, f"{type(error).__name__}: {error}"


def group(stories):
    """Headlines that share enough distinctive words are treated as one event."""
    counts = {}
    for s in stories:
        s["words"] = words(s["title"] + " " + s["text"])
        for w in s["words"]:
            counts[w] = counts.get(w, 0) + 1
    clusters = []
    for s in sorted(stories, key=lambda s: s["date"]):
        rare = {w for w in s["words"] if counts[w] <= 12}
        best = max(clusters, key=lambda c: len(rare & c["words"]), default=None)
        if best and len(rare & best["words"]) >= 4 and len(rare & best["words"]) / max(1, min(len(rare), 14)) >= 0.35:
            best["stories"].append(s)
            best["words"] |= rare
        else:
            clusters.append(dict(stories=[s], words=set(rare)))
    return clusters


def main():
    hours = float(sys.argv[1]) if len(sys.argv) > 1 else 36
    since = dt.datetime.now(dt.timezone.utc) - dt.timedelta(hours=hours)
    stories = []
    with futures.ThreadPoolExecutor(10) as pool:
        for name, found in pool.map(load, FEEDS.items()):
            if isinstance(found, str):
                print(f"({name} unavailable: {found})")
            else:
                stories += [s for s in found if s["date"] >= since and ABOUT_AI.search(s["title"] + " " + s["text"])]
    past = history()
    clusters = group(stories)
    clusters.sort(key=lambda c: (-len({s["outlet"] for s in c["stories"]}), -max(s["date"] for s in c["stories"]).timestamp()))
    print(f"\n{len(stories)} stories in {len(clusters)} groups from the last {hours:g} hours\n")
    for c in clusters[:45]:
        outlets = sorted({s["outlet"] for s in c["stories"]})
        urls = {s["url"].split("?")[0].rstrip("/") for s in c["stories"]}
        seen = next((p for p in past if urls & set(p["urls"])), None)
        print(f"[{len(outlets)}] {c['stories'][-1]['title']}" + (f"   << ALREADY COVERED {p_date(seen)}: {seen['title']}" if seen else ""))
        print(f"     {c['stories'][-1]['text'][:200]}")
        for s in c["stories"][-6:]:
            print(f"     {s['date']:%d %b %H:%M} {s['outlet']}: {s['url']}")
        print()


def p_date(item):
    return item["date"][:10]


if __name__ == "__main__":
    main()
