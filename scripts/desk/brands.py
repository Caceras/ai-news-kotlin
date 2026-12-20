"""Supplier marks from @lobehub/icons-static-png 2.13.0 (see LobeHub-LICENSE)."""
import hashlib
import io
import tarfile
import urllib.request
from pathlib import Path

FOLDER = Path('content/media/logos')
MARKS = """openai google anthropic meta kimi gemini deepmind claude deepseek qwen mistral zai
nvidia perplexity recraft cohere minimax bfl aws microsoft bytedance elevenlabs fishaudio liquid
voyage tencent alibaba openrouter aionlabs typesafeai cloudflare morph upstage baseten stepfun
assemblyai xiaomimimo krea sakana xai baai baidu perceptron runway reka relace langchain grok
huggingface ideogram stability luma adobe github apple flux sora""".split()
URL = 'https://registry.npmjs.org/@lobehub/icons-static-png/-/icons-static-png-2.13.0.tgz'


def install():
    missing = [key for key in MARKS if not (FOLDER/(key+'.png')).exists()]
    if not missing:
        return
    archive = urllib.request.urlopen(URL,timeout=60).read(32_000_000)
    if hashlib.sha256(archive).hexdigest() != 'ca888e202e13d8c6dd635b266c56fed192964d8a0c07ed65efc5666b53609ad1':
        raise ValueError("Unexpected icon bundle")
    with tarfile.open(fileobj=io.BytesIO(archive)) as tar:
        for key in missing:
            name = 'package/light/'+key
            path = name+'-color.png' if name+'-color.png' in tar.getnames() else name+'.png'
            (FOLDER/(key+'.png')).write_bytes(tar.extractfile(path).read())


if __name__ == '__main__':
    install()
