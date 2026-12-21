"""Select, source, illustrate and validate a rolling edition before narration."""
import base64
from datetime import datetime, timezone, timedelta
import gzip
from hashlib import sha256
import json
import os
from pathlib import Path
import re
import runpy

import art
from sources import candidates, LABS
from write import brief, TITLE_LIMIT, MIN_WORDS, MAX_WORDS

PUBLISH = runpy.run_path('scripts/publish-post.py')
PATH = Path('content/posts.json')
MEDIA = 'https://raw.githubusercontent.com/Caceras/ai-news-kotlin/main/content/media/'
BYLINE = 'AI Brief · Automated'
NOW = datetime.now(timezone.utc)


def post(key, date, kind, lines, label, url):
    headline,deck,*paras=lines
    return dict(id=key,publishedAt=date,format=kind,title=headline,summary=deck,
                category='RESEARCH' if kind in ('BENCHMARK','EVALUATION') else 'PRODUCTS',
                author=BYLINE,imageUrl=MEDIA+key+'.webp',imageCredit='Illustration by AI Brief',
                blocks=[dict(type='paragraph',text=line) for line in paras]+[dict(type='link',text=label,url=url)])


def ranking_report(rows):
    a,b,c = rows[:3]
    gap = round(a['score'] - b['score'], 1)
    title = f"{a['name']} leads the Intelligence Index"
    if not gap:
        title = f"{a['name']} shares first place"
    second = f"{b['name']} scored {b['score']:.1f} and {c['name']} scored {c['score']:.1f}."
    deck = f"{a['maker']}’s {a['name']} scored {a['score']:.1f} on the Artificial Analysis Intelligence Index. {second}"
    lead = (f"The first two entries are separated by {gap:.1f} points at the precision shown by Artificial Analysis."
            if gap else "The first two entries have identical scores at the precision shown by Artificial Analysis.")
    lead += (f" The distance from {b['name']} to {c['name']} is {b['score']-c['score']:.1f} points."
             f" Across the top three, the spread is {a['score']-c['score']:.1f} points.")
    makers = list(dict.fromkeys(r['maker'] for r in rows))
    field = (f"The {len(rows)} entries in this snapshot come from {len(makers)} developers. "
             f"The table extends down to {rows[-1]['name']} from {rows[-1]['maker']}, "
             f"which scored {rows[-1]['score']:.1f}. That puts {a['score']-rows[-1]['score']:.1f} points between the first and last entries.")
    if len(rows) > 3:
        left,right = max(zip(rows,rows[1:]),key=lambda pair: pair[0]['score']-pair[1]['score'])
        if left['score'] > right['score']:
            field += (f" The largest step between adjacent entries is {left['score']-right['score']:.1f} points, "
                      f"between {left['name']} and {right['name']}.")
    return [title, deck, lead, field,
            f"AI Brief takes the highest reported configuration for each model name. That gives {a['name']} one place in the table even when the source lists several settings. Changing those settings can change the score a developer sees.",
            "The overall number combines results from different evaluations. Two models close together in the table can still handle an individual task differently. The source breaks out the underlying tests so readers can compare results for the work they care about.",
            "The Models tab shows the latest available standings under Intelligence. The index does not measure the time a user waits for a reply or the price of generating it."]


def listing_report(model, models):
    from decimal import Decimal
    label = model['name']
    inputs = model['input'].replace(',', ', ')
    outputs = model['output'].replace(',', ', ')
    title = f"{label} joins OpenRouter"
    deck = f"{model['maker']}’s {label} accepts {inputs} as input and produces {outputs}."
    if model.get('open'):
        deck += " Its weights are publicly available."
    details = [f"The catalogue identifies this route as {model['id']}. That identifier selects the listing when an application sends a request. A model with a similar display name can have a different identifier, price or set of supported inputs."]
    if model.get('context'):
        details.append(f"The listing specifies a context window of {model['context']:,} tokens. A long conversation can use part of that budget before a new question arrives. The system instructions, earlier exchanges and any documents supplied with the request all take up space.")
    if 'text' in inputs and 'text' in outputs and all(model.get(k) is not None for k in ('prompt','completion')):
        pin,pout = (Decimal(model[k]) for k in ('prompt','completion'))
        if min(pin,pout) >= 0:
            def usd(amount):
                return '$' + format(amount.normalize(),'f')
            if pin+pout:
                details.append(f"The listed text rates are {usd(pin*1000000)} per million input tokens and {usd(pout*1000000)} per million output tokens. For example, a request with 10,000 input tokens and a reply of 1,000 tokens would cost {usd(pin*10000+pout*1000)} at those rates, before any other charges. The example uses the standard rate for uncached text and assumes the entire reply is billed at the output rate.")
            else:
                details.append("The advertised input and output rates for text are both zero. The price fields describe the cost per token. They leave open how many requests a particular account can send and how much capacity is available.")
    siblings = [m for m in models if m['id'].startswith(model['id']+':') and m.get('listed')]
    if siblings:
        details.append(f"OpenRouter also lists {siblings[0]['name']} under a separate identifier. When looking up a provider or a rate, check which version the page describes. The figures here apply to the {label} listing.")
    details.append(f"The date on this report records when {label} appeared on OpenRouter. {model['maker']} may have offered access through another service earlier. The linked page shows the current providers for this route and any changes to its limits since the listing appeared.")
    return [title, deck, *details]


def metrics(data):
    extras=data['extras']
    ranks=extras['rankings']
    rows=ranks['entries']
    if len(rows)>=3 and NOW-PUBLISH['instant'](ranks['checkedAt']) < timedelta(days=3):
        key=sha256(json.dumps([(i['name'],i['score']) for i in rows[:3]]).encode()).hexdigest()[:16]
        lines=ranking_report(rows)
        if fits(lines):
            yield post('desk-index-'+key,ranks['checkedAt'],'BENCHMARK',lines,ranks['metric'],ranks['sourceUrl'])
    models=json.loads(gzip.decompress(base64.b64decode(extras['directory']['gzip'])))
    for model in models:
        key=model['id']
        if not model.get('listed') or model.get('url') or key.startswith(('~','openrouter/')) or ':' in key:
            continue
        dt=datetime.fromtimestamp(model['listed'],timezone.utc)
        if not NOW-timedelta(days=3) <= dt <= NOW:
            continue
        lines = listing_report(model,models)
        if not fits(lines):
            continue
        yield post('desk-router-'+str(dt.date()),dt.isoformat().replace('+00:00','Z'),'RELEASE',lines,
                   model['name']+' on OpenRouter','https://openrouter.ai/'+key)
        break


def fits(lines):
    return (len(lines[0]) <= TITLE_LIMIT and len(lines[0].split()) <= 8 and len(lines[1]) <= 210
            and MIN_WORDS <= len(' '.join(lines[1:]).split()) <= MAX_WORDS)


def similar(a,b):
    def tokens(t):
        return set(re.findall(r'[a-z0-9]{4,}',t.lower())) - {'this','that','with','from','what','have','your','their','about','first','model','models'}
    x,y=tokens(a),tokens(b)
    return len(x & y)>=3 and len(x & y)/max(1,min(len(x),len(y)))>=.57


def select_reports(items,posts,now,last,catch_up):
    """Prioritize new news, then recover recent reports missed due to caps or delayed feeds."""
    ids={p['id'] for p in posts}
    urls={b['url'].rstrip('/') for p in posts for b in p.get('blocks',[]) if b['type']=='link'}
    cutoff=now-timedelta(hours=72)
    if last:
        cutoff=max(cutoff,PUBLISH['instant'](last)-timedelta(hours=1))
    recent=[]
    earlier=[]
    for item in sorted(items,key=lambda i:i['date'],reverse=True):
        url=item['url'].rstrip('/')
        stamp=PUBLISH['instant'](item['date'])
        if stamp>now or item['id'] in ids or url in urls:
            continue
        if any(similar(item['title'],p['title']) for p in posts):
            continue
        ids.add(item['id'])
        urls.add(url)
        if stamp>=cutoff:
            recent.append(item)
        elif catch_up and stamp>=now-timedelta(hours=36) and item['kind']!='RUMOUR':
            earlier.append(item)
    queue=[]
    for category in ['RELEASE','REVIEW','RUMOUR','EVALUATION','LAB','NEWS']:
        order=sorted(recent,key=lambda x:x['source'] not in LABS) if category=='RELEASE' else recent
        matches=[x for x in order if x not in queue and
                 (x['source'] in LABS if category=='LAB' else x['kind']==category)]
        queue.extend(matches[:2 if category in ('RUMOUR','RELEASE') else 1])
    queue.extend(x for x in recent if x not in queue)
    return [(x,False) for x in queue]+[(x,True) for x in earlier]


def create():
    data=json.loads(PATH.read_text())
    old=data['posts']
    ids={p['id'] for p in old}
    fresh=[]
    def add(p):
        if p['id'] in ids or any(other['id']==p['id'] for other in fresh):
            return False
        if not fits([p['title'],p['summary']]+[b['text'] for b in p['blocks'] if b['type']=='paragraph']):
            raise ValueError('editorial length')
        PUBLISH['validate'](dict(version=1,posts=[p]))
        art.draw(p,Path('content/media')/(p['id']+'.webp'))
        fresh.append(p)
        print('Ready',p['format'],p['title'],flush=True)
        return True
    for p in metrics(data):
        add(p)
    items=candidates(NOW)
    if not items:
        print('::warning::No eligible news feed entries. Check the source log.')
    last=data.get('deskCheckedAt')
    queue=select_reports(items,old,NOW,last,os.environ.get('GITHUB_EVENT_NAME') in ('schedule','workflow_dispatch'))
    print('Unseen reports',len(queue),'including',sum(backfill for _,backfill in queue),'from earlier cycles',flush=True)
    outlets=set()
    formats=set()
    count=0
    attempts=0
    recovered=0
    for item,backfill in queue:
        if backfill and count>=2:
            break
        if count >= (4 if last else 6) or attempts>=15:
            break
        if item['kind'] in {'RELEASE','RUMOUR'} & formats:
            continue
        if item['source'] in outlets or any(similar(item['title'],p['title']) for p in fresh):
            continue
        attempts+=1
        try:
            kind,lines=brief(item)
            if backfill and kind=='RUMOUR':
                continue
            p=post(item['id'],item['date'],kind,lines,item['source']+(' · Original review' if kind=='REVIEW' else ' · Source'),item['url'])
            if any(similar(p['title'],other['title']) for other in fresh+old):
                continue
            if add(p):
                count+=1
                recovered+=int(backfill)
                outlets.add(item['source'])
                formats.add(kind)
        except (ValueError, KeyError, TypeError, OSError) as exc:
            print('Skipped',item['id'],str(exc)[:90],flush=True)
    print('Reports tried',attempts,'accepted',count,'recovered',recovered,flush=True)
    if attempts and not count:
        print('::warning::No generated briefs passed. Retaining last successful ingest time.')
    if not fresh:
        return
    if count:
        data['deskCheckedAt']=NOW.isoformat().replace('+00:00','Z')
    owner=[p for p in old if not p['id'].startswith('desk-')]
    rolling=sorted(fresh+[p for p in old if p['id'].startswith('desk-')],key=lambda p:p['publishedAt'],reverse=True)
    data['posts']=sorted(owner+rolling[:max(0,min(110,190-len(owner)))],key=lambda p:p['publishedAt'],reverse=True)
    PUBLISH['write'](data)


if __name__ == '__main__':
    create()
