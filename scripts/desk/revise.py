"""Apply queued copy edits only to the reviewed versions before re-recording."""
from pathlib import Path
import json

def revise():
    path = Path('content/posts.json')
    data = json.loads(path.read_text())
    changes = json.loads(Path(__file__).with_name('revisions.json').read_text())
    changed = 0
    for p in data['posts']:
        correction = changes.get(p['id'])
        if not p['id'].startswith('desk-') or not correction or not p.get('audioUrl','').endswith('/' + correction['previous']):
            continue
        copy = [correction['summary'], *correction['paragraphs']]
        if not (8 <= len(correction['title']) <= 48 and 170 <= len(' '.join(copy).split()) <= 320):
            raise ValueError('Check length of revised headline and article')
        links = [b for b in p['blocks'] if b['type'] == 'link']
        p.update(title=correction['title'], summary=correction['summary'],
                 blocks=[dict(type='paragraph',text=t) for t in correction['paragraphs']] + links)
        del p['audioUrl']
        changed += 1
    if not changed or changed != len(changes):
        raise ValueError('Check the current article and previous recording before revising')
    path.write_text(json.dumps(data,ensure_ascii=False,indent=2)+'\n')
    return changed

if __name__ == '__main__':
    print(revise())
