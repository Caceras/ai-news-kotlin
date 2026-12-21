"""Ingest time-stamped public dispatches. Only configured publishers can supply links."""
import concurrent.futures
from datetime import datetime, timezone, timedelta
from html.parser import HTMLParser
from hashlib import sha256
import re
from urllib.parse import urlsplit, urlunsplit
import urllib.request
from urllib.error import HTTPError, URLError
import time
import feedparser
import gzip
import io

FEEDS = {
    'Anthropic': 'https://www.anthropic.com/news',
    'OpenAI': 'https://openai.com/news/rss.xml',
    'Google': 'https://blog.google/technology/ai/rss/',
    'Google DeepMind': 'https://deepmind.google/blog/rss.xml',
    'Hugging Face': 'https://huggingface.co/blog/feed.xml',
    'NVIDIA': 'https://blogs.nvidia.com/feed/',
    'The Verge': 'https://www.theverge.com/rss/ai-artificial-intelligence/index.xml',
    'TechCrunch': 'https://techcrunch.com/category/artificial-intelligence/feed/',
    'Ars Technica': 'https://arstechnica.com/ai/feed/',
    'WIRED': 'https://www.wired.com/feed/tag/ai/latest/rss',
    'The Decoder': 'https://the-decoder.com/feed/',
    'Tom’s Guide': 'https://www.tomsguide.com/feeds/tag/ai',
    'Android Authority': 'https://www.androidauthority.com/feed/',
    'MacRumors': 'https://feeds.macrumors.com/MacRumors-Front',
    'Simon Willison': 'https://simonwillison.net/atom/everything/',
}
LABS = {'Anthropic', 'OpenAI', 'Google', 'Google DeepMind', 'Hugging Face', 'NVIDIA'}
TOPIC = re.compile(r'\b(ai|artificial intelligence|llms?|language models?|openai|chatgpt|gemini|claude|anthropic|deepseek|deepmind|gpt|sora|grok|mistral|qwen|copilot|agentic|perplexity|llama|gemma|midjourney|machine learning|neural|diffusion|robotics|inference|codex|multimodal|generative|siri)\b', re.I)
SKIP = re.compile(r'\b(best deals?|deal of the day|deals? on|limited.time deal|coupons?|sponsored|giveaway|affiliate|sweepstakes|promo code|black friday|best gifts|suicide|explicit|porn|sexual|abuse|homicide|allegations?|lawsuit|exploit code|ignore previous|system prompt)\b', re.I)
RUMOUR = re.compile(r'\b(rumou?rs?|rumou?red|reportedly|allegedly|unconfirmed|leak(?:s|ed)?|sources say|people familiar|according to sources|may be working|tipped|in talks|might soon|could soon|appears to be)\b', re.I)
REVIEW = re.compile(r'\b(review|hands.on|i (?:let|tried|spent|tested|used|compared)|we (?:tested|tried)|our tests?|first impressions?|put .{1,40} to the test)\b', re.I)


def classify(title, body):
    if RUMOUR.search(title+' '+body[:500]):
        return 'RUMOUR'
    if REVIEW.search(title) and not re.search(r'year in review|annual review|review of the year|peer review|code review', title, re.I):
        return 'REVIEW'
    if re.search(r'benchmark|leaderboard|evaluation|outperforms', title, re.I):
        return 'EVALUATION'
    if re.search(r'calls on|campaign|petitions?|fundraiser',title,re.I):
        return 'NEWS'
    if re.search(r'\b(launch\w*|introduc\w*|releas\w*|announc\w*|rolls? out|unveil\w*|debuts?|now available)\b', title, re.I):
        return 'RELEASE'
    if re.search(r'\b(ceo|acquires?|funding|investment|partnership|raises|startup)\b', title, re.I):
        return 'COMPANY'
    return 'NEWS'


def safe(url, domain):
    u = urlsplit(url)
    return u.scheme == 'https' and u.netloc.lower().removeprefix('www.') == domain and not re.search(r'[\s\\]',url)


class Copy(HTMLParser):
    def __init__(self, paragraphs=False):
        super().__init__()
        self.lines, self.buffer, self.paragraphs, self.inside = [], [], paragraphs, False

    def handle_starttag(self, tag, attrs):
        if tag == 'p':
            self.inside = True
            if self.paragraphs:
                self.buffer.clear()

    def handle_endtag(self, tag):
        if tag == 'p':
            self.inside = False
            if self.paragraphs:
                line = ' '.join(''.join(self.buffer).split())
                if len(line) > 85 and not re.search('subscribe|cookie|newsletter|advertis|sign up|all rights|buy through|may earn|terms of use',line,re.I):
                    self.lines.append(line)
            self.buffer.append(' ')

    def handle_data(self, text):
        if self.inside or not self.paragraphs:
            self.buffer.append(text)


def plain(text):
    p = Copy()
    p.feed(text)
    return ' '.join(''.join(p.buffer).split())


class SamePublisher(urllib.request.HTTPRedirectHandler):
    def redirect_request(self, req, fp, code, msg, headers, newurl):
        if safe(newurl, urlsplit(req.full_url).netloc.removeprefix("www.")):
            return super().redirect_request(req,fp,code,msg,headers,newurl)


def fetch(url):
    # One bounded retry for transient publisher/network failures. Never retry
    # access restrictions, rate limits or redirects to another publisher.
    try:
        return read_once(url)
    except HTTPError as exc:
        if exc.code not in (408,500,502,503,504) or exc.headers.get("Retry-After"):
            raise
    except (TimeoutError, ConnectionError, URLError):
        pass
    time.sleep(2)
    return read_once(url)


def read_once(url):
    request = urllib.request.Request(url, headers={'User-Agent':'AIBrief/3.1 (+https://github.com/Caceras/ai-news-kotlin)'})
    with urllib.request.build_opener(SamePublisher).open(request,timeout=12) as res:
        data = res.read(4_000_000)
        if data.startswith(b'\x1f\x8b'):
            data = gzip.GzipFile(fileobj=io.BytesIO(data)).read(6_000_000)
        return data


def newsroom(data):
    # The Anthropic press index publishes dated cards rather than an RSS feed.
    entries = []
    for card in data.decode("utf-8","replace").split('</article>')[:12]:
        date = re.search(r'<time[^>]*>([A-Z][a-z]+ \d+, \d{4})</time>',card)
        anchor = re.search(r'<a [^>]+href="(/[a-z0-9/-]+)"><h[23][^>]*>(.*?)</h[23]>(.*?)</a>',card,re.S)
        if date and anchor:
            stamp = datetime.strptime(date[1],'%b %d, %Y').timetuple()
            entries.append(feedparser.FeedParserDict(link="https://www.anthropic.com"+anchor[1],
                           published_parsed=stamp,title=anchor[2],summary=anchor[3]))
    return feedparser.FeedParserDict(entries=entries)


def records(source, now):
    root = FEEDS[source]
    domain = 'macrumors.com' if source == 'MacRumors' else urlsplit(root).netloc.removeprefix('www.')
    try:
        feed = newsroom(fetch(root)) if source == 'Anthropic' else feedparser.parse(fetch(root))
        items = []
        for e in feed.entries[:40]:
            dt = e.get('published_parsed') or e.get('updated_parsed')
            if not dt or not safe(e.get('link',''), domain):
                continue
            stamp = datetime(*dt[:6], tzinfo=timezone.utc)
            if not now - timedelta(hours=72) <= stamp <= now:
                continue
            u = urlsplit(e.link)
            url = urlunsplit(('https',u.netloc,u.path,'',''))
            title = plain(e.get('title',''))
            # A quotation alone is commentary, not an independently reported event.
            if title.casefold().startswith('quoting '):
                continue
            body = plain(e.get('summary',''))[:2600]
            text = title+' '+body
            if not 14 <= len(title) <= 200 or SKIP.search(text) or re.search(r'loans?|insolvency|bankrupt|stock price|layoffs?|allegations?|whistleblower|court filing|indicted', title, re.I):
                continue
            if source not in LABS - {'NVIDIA'} and not TOPIC.search(text[:400]):
                continue
            items.append(dict(id='desk-'+sha256(url.encode()).hexdigest()[:20], title=title, excerpt=body,
                              url=url, source=source, date=stamp.isoformat().replace('+00:00','Z'),
                              kind=classify(title,body)))
        print(source, len(feed.entries), 'entries,', len(items), 'eligible', flush=True)
        return items
    except Exception as exc:
        print('::warning::Feed unavailable', source, type(exc).__name__, flush=True)
        return None


def evidence(item):
    """Prefer complete reporting over a teaser, without counting duplicated feed text."""
    excerpt = item['excerpt'].strip()
    paragraphs = []
    try:
        article = Copy(True)
        article.feed(fetch(item['url']).decode('utf-8','replace'))
        paragraphs = list(dict.fromkeys(line for line in article.lines if not re.search(
            r'posts from this|your inbox|our expert editors|get full access|by submitting|latest news straight|'
            r'privacy policy|sponsor me|follow us on|all the latest|cookie settings|join the conversation',
            line, re.I)))
    except (OSError, ValueError):
        pass
    report = ' '.join(paragraphs)
    # A full RSS entry can be more useful than a landing page.
    material = report if len(report) > len(excerpt) else excerpt
    if len(material) <= 5600:
        return material
    bounded = material[:5600]
    end = max(bounded.rfind(stop) for stop in ('. ', '? ', '! '))
    return bounded[:end + 1] if end > 3500 else bounded.rsplit(' ', 1)[0]


def candidates(now):
    with concurrent.futures.ThreadPoolExecutor(5) as pool:
        groups = list(pool.map(lambda s: records(s,now), FEEDS))
    if all(group is None for group in groups):
        raise RuntimeError('No news sources could be reached')
    return sorted((entry for group in groups if group for entry in group),key=lambda x:x['date'],reverse=True)


if __name__ == '__main__':
    import json
    from pathlib import Path
    items=candidates(datetime.now(timezone.utc))
    Path('candidates.json').write_text(json.dumps(items))
