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
    def test_heads_name_the_subject_without_a_topic_list(self):
        from write import headline_ok
        reference = dict(headline='OpenAI adds live video to ChatGPT', report='Samsung Galaxy may get ChatGPT.')
        self.assertTrue(headline_ok('OpenAI adds live video to ChatGPT', reference))
        self.assertTrue(headline_ok('Galaxy phones may get ChatGPT', reference))
        for title in ['AI changes the future of work','Company announces a tool',
                      'What OpenAI means for chat','OpenAI adds voice, video and tools',
                      'Microsoft introduces live video','OpenAI ' + 'x'*42]:
            self.assertFalse(headline_ok(title,reference), title)

    def test_repeat_and_length_checks_include_distant_paragraphs(self):
        import json
        from write import check
        reference = json.dumps(dict(headline='OpenAI launches a model',report='Text'))
        lines = ['OpenAI launches a model', 'The model can read the words in a picture.',
                 *[' '.join(c + chr(97+i) for i in range(25)) + ' ' +
                    ' '.join(c+c+chr(97+i) for i in range(15)) for c in 'abcde']]
        check(lines, reference)
        with self.assertRaisesRegex(ValueError,'length'):
            check(lines[:-1],reference)
        with self.assertRaisesRegex(ValueError,'redundant'):
            check(lines[:-1]+lines[2:3],reference)
        with self.assertRaisesRegex(ValueError,'repeated'):
            repeated = '. These results came from one test.'
            check(lines[:2]+[lines[2]+repeated]+lines[3:-1]+[lines[-1]+repeated],reference)

        with self.assertRaisesRegex(ValueError,'repeated example'):
            details = [' plans a holiday dinner with festive decor', ' finds festive decor for a holiday dinner',
                       ' adds decor for a festive holiday dinner']
            check(lines[:2]+[p+extra for p,extra in zip(lines[2:],details)]+lines[5:],reference)

        with self.assertRaisesRegex(ValueError,'repeated detail'):
            opening = 'Past recipe searches guide dinner choices.'
            first = 'Dinner choices depend on past searches for recipes. '
            check([lines[0],opening,first+lines[2]]+lines[3:],reference)

    def test_no_article_from_a_teaser(self):
        from write import brief
        with patch('write.evidence', return_value='An AI release.'), patch('write.complete') as model:
            with self.assertRaisesRegex(ValueError,'insufficient evidence'):
                brief({})
            model.assert_not_called()

    def test_long_form_source_prefers_full_article_without_duplicating_excerpt(self):
        from sources import evidence
        line = 'The model received an image and a short description of the task. ' * 3
        with patch('sources.fetch', return_value=(f'<p>{line}</p>'*2+'<p>'+'Other evidence. '*32+'</p>').encode()):
            text = evidence(dict(excerpt=line,url='https://example.org/article'))
            self.assertEqual(3,text.count('The model'))
            self.assertIn('Other evidence.',text)

    def test_metric_articles_have_specific_evidence_and_respect_ties(self):
        from edition import fits, listing_report, ranking_report
        rows=[dict(name='Alpha',maker='Lab',score=80),dict(name='Beta',maker='Team',score=80),
              dict(name='Gamma',maker='Studio',score=77)]
        result=ranking_report(rows)
        self.assertTrue(fits(result))
        self.assertIn('shares first',result[0])
        entry=dict(id='lab/alpha',maker='Lab',name='Alpha',input='text',output='text',
                   context=32768,prompt='0.000001',completion='0.000003')
        article=listing_report(entry,[entry])
        self.assertTrue(fits(article))
        self.assertIn('$0.013',' '.join(article))
        self.assertIn('32,768',' '.join(article))
        self.assertFalse(fits(listing_report(dict(entry,context=0,output='video'),[])))

    def test_dates_are_checked_together(self):
        with self.assertRaisesRegex(ValueError, 'unsupported date'):
            qualifiers(['In November 2024 the change arrived.'], 'In 2024 it launched. A change came in November 2026.')

    def test_do_not_repeat_names_or_strip_rumour_qualification(self):
        from write import brief, headline_ok
        reference = dict(headline='Samsung may add ChatGPT', report='Samsung Galaxy may get ChatGPT.')
        self.assertFalse(headline_ok('ChatGPT adds Hey ChatGPT',reference))
        item = dict(title='Samsung Galaxy rumour',source='Android Authority')
        with patch('write.evidence', return_value='AI app feature. '*80), patch('write.draft',return_value=['Samsung adds ChatGPT','A new app feature.']):
            with self.assertRaisesRegex(ValueError,'unqualified report'):
                brief(item)

    def test_length_retry_and_story_assembly(self):
        import json
        from write import draft, OUTPUT
        material = json.dumps(dict(headline='OpenAI launches a model',report='Text'))
        short = dict.fromkeys(OUTPUT,'A short sentence.')
        short.update(headline='OpenAI launches a model',deck='The model can read the words in a picture.')
        full = short.copy()
        for k,c in zip(OUTPUT[2:],'abcdefghij'):
            full[k]=' '.join(c+chr(97+i) for i in range(20))+'.'
        with patch('write.complete',side_effect=[short,full]) as generator:
            lines = draft('Source only',material)
            self.assertEqual(generator.call_count,2)
            self.assertEqual(7,len(lines))
            self.assertEqual(full['event']+' '+full['who_and_when'],lines[2])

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
