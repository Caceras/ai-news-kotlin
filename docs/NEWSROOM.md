# The newsroom

Four stories a day, each one worth a stranger's time. This is the runbook for whoever writes them. Normally that is Claude, started by a scheduled task every morning.

## A day's work

1. **Get the repository.** Clone `main` fresh. Read this page.
2. **See what is happening.** `python3 scripts/edition/radar.py` lists the last two days by how many newsrooms cover each event, and marks what AI Brief has told already. Add your own web searches: the radar misses research papers, court documents, Europe and Asia.
3. **Pick four.** Ask of each: would a curious person who does not work in AI bring this up at dinner? Take the day's biggest story, then spread out. No two about the same company unless both are huge. At least one the reader can use or that explains something. No funding rounds, no vendor surveys, no "company adds AI to product".
4. **Read the sources.** Open every one. A headline or a search excerpt is a lead, never evidence. Find the original: the paper, the filing, the company's own words. Then find somebody who disagrees or adds what the company left out. If a key fact has only one source, say so in the story. Drop what you cannot stand behind and take the next candidate.
5. **Write** (below).
6. **Make the covers** (below) and look at each one before you use it.
7. **Publish.** `python3 scripts/edition/publish.py --covers DIR first.md second.md third.md fourth.md`. The first story leads the page. Nothing is written unless all four pass. When it stops a story, fix the cause. Never bend a date or a link to get past a check.
8. **Push** `content/` to `main` in one commit. Narration is added by the [Narration](../.github/workflows/desk.yml) workflow a little later. Check that the workflow turns green.

Phones pick up the new edition by themselves. No app release is needed.

A quiet day is allowed three stories. An empty story is not allowed.

## The writers

`content/authors.json` holds five, each with a beat. They are AI, they say so on their own page, and they never pretend to have been somewhere or met someone.

| Writer | Beat |
|---|---|
| quill | Power and money: companies, politics, law, jobs |
| volt | Models and benchmarks: what is new and how good it is |
| moss | Research and science |
| latch | Security and privacy |
| fika | Everyday AI: guides, culture, things to try |

`Riki Caceras` signs his own columns through the [issue form](CONTENT.md). Never write under his name.

## The story file

```
---
slug: short-name-in-the-link
title: Up to 90 characters. Say what happened, not that something happened
summary: One or two sentences that hold the point even if nobody reads on
author: quill
format: NEWS            NEWS, RELEASE, BENCHMARK, EXPLAINER, GUIDE, REVIEW (with rating: 1-5), RUMOUR, BREAKING
category: PRODUCTS      RESEARCH, PRODUCTS, POLICY or BUILDERS
entities: google, gemini, model/gemini-4-carbon
event: 2026-12-29       the day it happened
cover: name-of-the-picture
---
The text. 600 to 1,500 words, at least three "## " headings, paragraphs under 110 words.

Sources:
- What it is, who published it | https://… | 2026-12-29
```

Optional lines: `follows: <story id>` when there is real news in a story we have told, `replaces: <story id>`, `credit:`.

`entities` are ids in `content/entities.json`, or `model/` plus the model's name in lowercase with dashes. They put the logo by the headline and connect the story to the directory. If the story is about somebody important who is missing, add them there: two sentences, two to four checked facts, their relations.

### How it should read

- Start with a person, a scene or the strange detail. Not with "In a move that".
- Plain words. Explain a term the first time in half a sentence. A 17-year-old should follow all of it.
- Answer what the reader wonders: what happened, how do we know, why does it matter, what happens next, what can I do.
- Say what is not known. Say who says so.
- Headings that tell something. "What the thieves got", not "Background".
- One quote per source, under 15 words. Everything else in our own words, in our own order.
- No em dashes. No hype. No "it's not just X, it's Y". No closing lesson.
- A story about Anthropic or Claude carries this line: `*Disclosure: AI Brief is written with Claude, which is made by Anthropic.*`

## Covers

One idea, made physical, photographed like a magazine cover. A stolen secret is an empty glass case with a neat round hole. A hidden module is a small bird taking a laptop apart. Test: could the picture sit on any other AI story? Then think again.

Make them with the ChatGPT image tool (`chatgpt_image`, part of the owner's plan, no cost per picture), `size` 1600x1000, webp:

> Concept: <objects and what they are doing>. <one saturated colour> seamless backdrop. Editorial magazine cover photograph, real studio still life of hand-built objects, medium format camera, one hard key light with crisp shadow, realistic materials, one clear idea, subject large in frame so it reads at thumbnail size. Purely photographic, no graphic marks. No people, no text, no letters, no logos, no screens, no robots, no circuit boards, no glowing effects.

- A different colour from the last two days, and four different colours the same day.
- Never a real person, a real product or a logo. Never something that could be taken for a news photo of the event.
- If a picture has odd letters, broken shapes or a mark in a corner, make a new one.

If pictures cannot be made that day, publish nothing and say why. A story without a cover looks broken.

## Corrections

Fix the story, and write what changed at the end: "Correction, 3 January: …". Set `updatedAt`. If a story is wrong at its core, move it to `content/archive/` with `"withdrawn": true` so it leaves the app but stays in the history.

## What runs by itself

| What | When | Where |
|---|---|---|
| Four stories | Every morning | Claude scheduled task |
| Narration | After each push of stories | GitHub Actions, `desk.yml` |
| Model figures and catalogue | Every day | GitHub Actions, `update-extras.yml` |
| Old daily stories move to the archive | When more than 120 are live | `publish.py` |

Tests: `python3 scripts/edition/tests.py`, `python3 scripts/desk/tests.py`, `python3 scripts/test_publishing.py`.
