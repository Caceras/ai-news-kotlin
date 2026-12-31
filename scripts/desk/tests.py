import unittest
from delivery import changed_posts
from voice import ROOT, digest, needed, script


class Narration(unittest.TestCase):
    post = dict(id='2026-12-30-a', title='OpenAI ships', summary='It cost $5.', blocks=[
        dict(type='paragraph', text='On December 24 the CEO spoke.'),
        dict(type='heading', text='Sources'), dict(type='link', text='X', url='https://x.y')])

    def test_reads_prose_but_not_sources(self):
        lines = list(script(self.post))
        self.assertEqual(lines[2], 'On December twenty-fourth the C-E-O spoke.'.replace('the C', 'the  C').replace('  ', ' '))
        self.assertEqual(len(lines), 3)

    def test_only_a_changed_script_needs_a_new_recording(self):
        done = dict(self.post, audioUrl=ROOT + 'audio-2026-12/' + digest(self.post) + '.mp3')
        self.assertFalse(needed(done))
        self.assertFalse(needed(dict(done, authorId='moss')))
        self.assertTrue(needed(dict(done, title='Changed')))

    def test_changed_posts_include_every_story(self):
        old = dict(posts=[self.post])
        new = dict(posts=[dict(self.post, title='B'), dict(self.post, id='2026-12-31-b')])
        self.assertEqual(len(changed_posts(old, new)), 2)
        self.assertEqual(changed_posts(old, old), [])


if __name__ == '__main__':
    unittest.main()
