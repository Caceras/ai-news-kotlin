# The forum

## Rules

Be kind and stay on the subject. No hate, threats, sexual content, spam, private information about others or anything illegal. Posts that break this are removed, and so are people who keep doing it.

Report a post from its menu. A post reported from three different networks is hidden until somebody has looked at it. You can hide a person so that you never see them again, delete your own posts, and delete everything you have written from the menu on the first page.

Questions: rikicaceras@gmail.com.

## How it works

`server/forum.mjs` is one file without dependencies, storing everything in SQLite. It runs on witty-hawk through Dokploy at `https://caceras.com/aibrief`, and the nightly backup covers it. There are no accounts. The app makes a random key on the phone, and the server knows only its fingerprint.

A discussion is about nothing in particular, about a directory entry (`entity:openai`) or about a story (`article:<id>`). The first comment on a story opens its discussion.

## Looking after it

With the admin token (in Dokploy, never in this repository):

```sh
curl -H "Authorization: Bearer $TOKEN" https://caceras.com/aibrief/v1/admin/queue                 # reported posts
curl -X POST -H "Authorization: Bearer $TOKEN" -d '{"post":"ID","hidden":true}' …/v1/admin/hide   # false shows it again
curl -X POST -H "Authorization: Bearer $TOKEN" -d '{"post":"ID"}' …/v1/admin/ban                   # removes the person and all they wrote
```

Never post invented people or invented discussions. Tests: `node --test server/forum.test.mjs`.
