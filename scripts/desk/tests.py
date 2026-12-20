import unittest
from art import headline_mark
from sources import classify, safe
from voice import script, digest, needed, ROOT
from write import check, named_actions, confirm
from unittest.mock import patch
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
        self.assertIn('An AI model.',list(script(p)))
        p['title']='OpenAI releases an API'
        self.assertEqual('Open AI releases an A-P-I.',next(script(p)))
        self.assertTrue(needed(p))

    def test_reject_new_numbers(self):
        with self.assertRaisesRegex(ValueError,'new number'):
            check(['The new AI model', 'A new model for complex document processing.', 'Many words '*8, 'It costs 70 dollars. '*4], 'AI cost')

    def test_cover_uses_only_headline_subject(self):
        self.assertEqual('anthropic', headline_mark('Claude leads the Intelligence Index'))
        self.assertIsNone(headline_mark('Gemini versus ChatGPT'))
        self.assertIsNone(headline_mark('Language models on the phone'))

    def test_unsupported_claims(self):
        for text in ['The director made an appearance on TV.', 'The agent works without storing data.', 'Jane Fiction sends an email.']:
            with self.assertRaises(ValueError):
                named_actions(text, 'A journalist tested an agent on a phone.')

    @patch('write.complete')
    def test_require_supported_draft(self, model):
        source='{"report":"The lab released a model"}'
        draft={'headline':'Lab releases model'}
        for result in (None, {}, {'publish':False,'error':''}, {'publish':True},
                       {'publish':'true','error':''}, {'publish':True,'error':'wrong person'}):
            model.return_value=result
            with self.assertRaises(ValueError):
                confirm(source,draft)
        model.return_value={'publish':True,'error':''}
        confirm(source,draft)
        with self.assertRaisesRegex(ValueError,'missing test setup'):
            confirm('{"report":"Phone mirrored on a Mac"}',{'headline':'A standalone phone app'})

    def test_notice_does_not_imply_lack_of_choice(self):
        evidence='The address changes without warning. The tag is removable.'
        named_actions('It changes without warning.', evidence)
        for claim in ('It happens without user warning or option.',
                      'There is no way to remove the tag.', 'Users cannot opt out.'):
            with self.assertRaisesRegex(ValueError, 'user control'):
                named_actions(claim,evidence)

    def test_duplicates(self):
        self.assertTrue(similar('OpenAI releases new ChatGPT desktop app','New ChatGPT desktop app launches at OpenAI'))
        self.assertFalse(similar('OpenAI launches a desktop app','OpenAI adds voice to mobile'))


if __name__ == '__main__':
    unittest.main()
