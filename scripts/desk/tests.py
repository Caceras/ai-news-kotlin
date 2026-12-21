import unittest
from art import headline_mark
from sources import classify, safe, fetch, candidates, records
from urllib.error import HTTPError, URLError
from voice import script, digest, needed, ROOT
from write import check, named_actions, confirm, qualifiers
from unittest.mock import patch
from datetime import datetime, timezone, timedelta
from edition import similar, select_reports
from delivery import changed_posts, verify_public


class Desk(unittest.TestCase):
    def test_published_links(self):
        for url in ('http://wired.com/x','https://wired.com.example.net','https://wired.com@evil.org','file:///'):
            self.assertFalse(safe(url,'wired.com'))
        self.assertTrue(safe('https://www.wired.com/ai','wired.com'))

    @patch('sources.time.sleep')
    @patch('sources.read_once')
    def test_feed_retries_are_bounded(self, read, wait):
        url='https://www.example.org/feed'
        read.side_effect=[URLError('temporary'), b'feed']
        self.assertEqual(fetch(url), b'feed')
        self.assertEqual(read.call_count,2)
        wait.assert_called_once_with(2)
        for status in (403,404,429,503):
            read.reset_mock()
            read.side_effect=HTTPError(url,status,'unavailable',{},None)
            with self.assertRaises(HTTPError):
                fetch(url)
            self.assertEqual(read.call_count,2 if status==503 else 1)

    @patch('sources.records')
    def test_unavailable_is_distinct_from_quiet(self, read):
        now=datetime.now(timezone.utc)
        read.return_value=None
        with self.assertRaises(RuntimeError):
            candidates(now)
        read.return_value=[]
        self.assertEqual(candidates(now),[])

    @patch('sources.fetch')
    def test_quote_only_is_not_news(self, fetch_feed):
        fetch_feed.return_value=b"""<rss version="2.0"><channel><item>
            <title>Quoting an AI researcher</title><link>https://simonwillison.net/quote/</link>
            <pubDate>Sun, 20 Dec 2026 18:30:00 GMT</pubDate>
            </item></channel></rss>"""
        self.assertEqual([],records('Simon Willison',datetime(2026,12,21,tzinfo=timezone.utc)))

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

    def test_late_reports_keep_original_dates_after_fresh_ones(self):
        now=datetime(2026,12,21,0,23,tzinfo=timezone.utc)
        last=(now-timedelta(hours=3)).isoformat()
        def report(name,hours,kind='NEWS'):
            return dict(id=name,title=name,url='https://example.com/'+name,source='Example',
                        kind=kind,date=(now-timedelta(hours=hours)).isoformat())
        new=report('fresh',2)
        delayed=report('delayed',16)
        issued=report('already',12)
        items=[delayed,report('future',-1),report('expired',37),report('speculation',9,'RUMOUR'),
               new,issued,dict(issued,id='another',url=issued['url']+'/'),dict(delayed)]
        old=[dict(id='some-id',title='Prior report',blocks=[dict(type='link',url=issued['url'])])]
        self.assertEqual([(new,False)],select_reports(items,old,now,last,False))
        self.assertEqual([(new,False),(delayed,True)],select_reports(items,old,now,last,True))
        self.assertEqual((now-timedelta(hours=16)).isoformat(),delayed['date'])

    def test_changed_reports_ignore_reordering_and_owner_posts(self):
        original={'id':'desk-one'}
        updated=dict(original,title='Edited')
        second={'id':'desk-two'}
        before={'posts':[original,second]}
        self.assertEqual([],changed_posts(before,{'posts':[second,original,{'id':'manual'}]}))
        self.assertEqual([updated],changed_posts(before,{'posts':[second,updated]}))

    @patch('delivery.read_public', return_value=b'{"posts":[]}')
    def test_stale_feed_fails_delivery_check(self, download):
        with self.assertRaisesRegex(ValueError, 'current edition'):
            verify_public([{'id':'desk-missing'}])

    @patch('delivery.read_public', return_value=b'{"posts":[{"id":"desk-one"},{"id":"desk-two","title":"Old"}]}')
    def test_unchanged_lead_cannot_mask_a_stale_correction(self, download):
        current={'posts':[{'id':'desk-one'},{'id':'desk-two','title':'Corrected'}]}
        with self.assertRaisesRegex(ValueError, 'current edition'):
            verify_public([],current)

    @patch('delivery.cover',return_value=b'correct')
    @patch('delivery.read_public')
    def test_incorrect_cover_fails_delivery_check(self, download, local):
        post={'id':'desk-new','imageUrl':'https://example.com/image'}
        download.side_effect=[b'{"posts":[{"id":"desk-new","imageUrl":"https://example.com/image"}]}',b'wrong']
        with self.assertRaisesRegex(ValueError, 'cover differs'):
            verify_public([post])

    def test_date_bound_must_survive_in_every_field(self):
        source='A setting rolls out now. Ads will begin no earlier than March 31.'
        qualifiers(['Meta rolls out a new setting','Ads could start no earlier than March 31.'],source)
        with self.assertRaisesRegex(ValueError,'earliest date'):
            qualifiers(['New setting starts March 31','Ads begin no earlier than March 31.'],source)

    def test_no_invented_finale_or_lost_qualifications(self):
        source='The apparently unscripted remarks came at the end of the show. The incoming Senate Majority Leader responded.'
        for claim in ('At the SNL finale', 'The Senate Majority Leader replied.', 'An unscripted plea'):
            with self.assertRaises(ValueError):
                qualifiers([claim],source)
        qualifiers(['The incoming Senate Majority Leader replied.','Apparently unscripted remarks'], source)

    def test_news_dates_in_narration(self):
        story=dict(id='desk-one', title='March 31', summary='May 2027 or June 2',blocks=[])
        self.assertEqual(list(script(story)), ['March thirty-first.', 'May 2027 or June second.'])

    def test_duplicates(self):
        self.assertTrue(similar('OpenAI releases new ChatGPT desktop app','New ChatGPT desktop app launches at OpenAI'))
        self.assertFalse(similar('OpenAI launches a desktop app','OpenAI adds voice to mobile'))


if __name__ == '__main__':
    unittest.main()
