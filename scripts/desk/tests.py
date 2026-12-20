import unittest
from sources import classify, safe
from voice import script, digest, needed, ROOT
from write import check
from edition import similar


class Desk(unittest.TestCase):
    def test_published_links(self):
        for url in ('http://wired.com/x','https://wired.com.example.net','https://wired.com@evil.org','file:///'):
            self.assertFalse(safe(url,'wired.com'))
        self.assertTrue(safe('https://www.wired.com/ai','wired.com'))

    def test_labelling(self):
        self.assertEqual('RUMOUR', classify('New model launches','Leaked slides'))
        self.assertEqual('REVIEW', classify('I tested a model',''))
        self.assertEqual('RELEASE', classify('Lab releases a new model',''))
        self.assertEqual('NEWS', classify('Our AI year in review',''))
        self.assertEqual('NEWS', classify('Group calls on Google, launches campaign',''))
        self.assertEqual('EVALUATION', classify('Model benchmark results',''))

    def test_audio_revision(self):
        p={'title':'Qwen','summary':'An AI model','blocks':[{'type':'link','url':'https://example.com'},{'type':'paragraph','text':'Read this.'}]}
        p['audioUrl']=ROOT+'audio-2026-12/'+digest(p)+'.mp3'
        self.assertFalse(needed(p))
        self.assertNotIn('https',str(list(script(p))))
        p['title']='New name'
        self.assertTrue(needed(p))

    def test_reject_new_numbers(self):
        with self.assertRaisesRegex(ValueError,'new number'):
            check(['The new AI model', 'A new model for complex document processing.', 'Many words '*8, 'It costs 70 dollars. '*4], 'AI cost')

    def test_duplicates(self):
        self.assertTrue(similar('OpenAI releases new ChatGPT desktop app','New ChatGPT desktop app launches at OpenAI'))
        self.assertFalse(similar('OpenAI launches a desktop app','OpenAI adds voice to mobile'))


if __name__ == '__main__':
    unittest.main()
