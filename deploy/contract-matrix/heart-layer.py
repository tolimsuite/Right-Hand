import copy, datetime, json, os, pathlib, sys, tempfile
from pathlib import Path
sys.path.insert(0, r'G:/Project/Heart')
os.environ.setdefault('TENCENT_API_KEY', 'test-key-p17')
import httpx
from app.core.config.settings import Settings
from app.domain.models.provider import ProviderRequest
from app.infrastructure.providers.base import ProviderFailure
from app.infrastructure.providers.model_registry import load_model_registry
from app.infrastructure.providers.tokenhub_adapter import TokenHubProviderAdapter

ROOT = Path(r'G:/Project/Heart')
OUT = Path(r'G:/Project/Right-Hand/.right-hand-local')
tmp = pathlib.Path(tempfile.mkdtemp(prefix='p17-heart-'))
settings = Settings(base_dir=ROOT, data_dir=tmp/'data', db_path=tmp/'m.db', object_dir=tmp/'objs', vector_path=tmp/'v.json', harness_dir=ROOT/'configs'/'harness')
registry = load_model_registry(settings)
source = json.loads((OUT/'p17-backend-layer.json').read_text(encoding='utf-8'))

def request_for(payload, defer=True):
    return ProviderRequest(
        task_id='p17task', trace_id='p17trace', provider='tencent', model=payload['model'],
        prompt=payload['raw_prompt'], params={},
        metadata={
            'capability_code': payload.get('capability_code'),
            'binding_code': payload.get('binding_code'),
            'capability_parameters': payload.get('parameters') or {},
            'orchestration_options': payload.get('options') or {},
            'defer_polling': defer,
        },
    )

def invoke(payload):
    calls = []
    def handler(request):
        body = json.loads(request.content)
        calls.append({
            'method': request.method, 'path': request.url.path,
            'query': request.url.query.decode('utf-8') if isinstance(request.url.query, bytes) else str(request.url.query),
            'body': body,
        })
        return httpx.Response(200, json={'task_id':'task_mock_p17','id':'task_mock_p17','taskId':'task_mock_p17','status':'succeeded','data':[{'url':'https://example.test/p17-result.png'}],'video_url':'https://example.test/p17-result.mp4','content':'ok'})
    try:
        with httpx.Client(transport=httpx.MockTransport(handler)) as client:
            adapter = TokenHubProviderAdapter('tencent', registry, client=client, sleep=lambda _: None)
            response = adapter.invoke(request_for(payload))
        return calls, None, getattr(response, 'metadata', {})
    except Exception as exc:
        return calls, exc, None

results = []
for rec in source['results']:
    out = {'modelCode': rec['modelCode'], 'modelType': rec['modelType'], 'capabilityCode': rec['capabilityCode'], 'scenario': rec['scenario'], 'ok': False}
    if not rec.get('captured'):
        out['error'] = 'no-captured-heart-payload'
        results.append(out)
        continue
    calls, error, metadata = invoke(rec['captured']['body'])
    out['calls'] = calls
    out['ok'] = len(calls) > 0 and error is None
    if error is not None:
        out['error'] = type(error).__name__ + ': ' + str(error)[:500]
    elif calls:
        out['responseStatus'] = (metadata or {}).get('provider_status') or (metadata or {}).get('pending')
    results.append(out)

# Negative audio cases stay entirely before the vendor wire call (MockTransport would record calls).
base_rec = next(r for r in source['results'] if r['modelCode'] == 'yt-video-humanactor' and r['scenario'] == 'all-non-default')
base_payload = base_rec['captured']['body']

def mutate_audio(kind):
    payload = copy.deepcopy(base_payload)
    params = payload['parameters']
    options = params.get('options') or {}
    if kind == 'missing':
        for key in ('audio_url', 'audioUrl', 'referenceAudios', 'audio_references'):
            params.pop(key, None)
        options.pop('audio_references', None)
        options.pop('audio_url', None)
        return payload
    entries = params.get('referenceAudios') or []
    assert entries, 'YT capture must include reference audio metadata'
    for entry in entries:
        if kind == 'format':
            entry['format'] = 'm4a'
        elif kind == 'too_large':
            entry['fileSize'] = 10 * 1024 * 1024 + 1
            entry['sizeBytes'] = 10 * 1024 * 1024 + 1
        elif kind == 'too_short':
            entry['durationMs'] = 1000
        elif kind == 'too_long':
            entry['durationMs'] = 61000
    return payload

negative = []
for kind in ('missing', 'format', 'too_large', 'too_short', 'too_long'):
    calls, error, _ = invoke(mutate_audio(kind))
    readable = str(error) if error is not None else ''
    negative.append({
        'case': kind, 'blocked': error is not None and not calls,
        'errorType': type(error).__name__ if error is not None else None,
        'statusCode': getattr(error, 'status_code', None) if error is not None else None,
        'message': readable[:300], 'vendorCalls': len(calls),
    })

payload = {
    'generatedAt': datetime.datetime.now().isoformat(),
    'results': results,
    'negativeYtAudio': negative,
}
(OUT/'p17-heart-layer.json').write_text(json.dumps(payload, ensure_ascii=False, indent=1), encoding='utf-8')
print('P17_HEART', json.dumps({
    'scenarios': len(results), 'ok': sum(1 for x in results if x['ok']),
    'failed': sum(1 for x in results if not x['ok']),
    'samples': [x.get('error') for x in results if not x['ok']][:10],
    'negative': negative,
}, ensure_ascii=False))
