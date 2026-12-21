"""One-time copy desk corrections, applied only to the reviewed versions."""
from pathlib import Path
import json

def revise():
    path = Path('content/posts.json')
    data = json.loads(path.read_text())
    changes = json.loads(Path(__file__).with_name('revisions.json').read_text())
    changed = 0
    for p in data['posts']:
        correction = changes.get(p['id'])
        if not correction or not p.get('audioUrl','').endswith('/' + correction['previous']):
            continue
        links = [b for b in p['blocks'] if b['type'] == 'link']
        p.update(title=correction['title'], summary=correction['summary'],
                 blocks=[dict(type='paragraph',text=t) for t in correction['paragraphs']] + links)
        del p['audioUrl']
        changed += 1
    if changed:
        path.write_text(json.dumps(data,ensure_ascii=False,indent=2)+'\n')
    return changed

if __name__ == '__main__':
    print(revise())
