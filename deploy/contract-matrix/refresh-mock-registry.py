"""Refresh the local functional mock registry from the updated Heart model registry.

Only the gitignored local mock fixture is written; it is restored from the pre-run snapshot after tests.
No external provider is contacted.
"""
import json, sys, tempfile
from pathlib import Path
HEART = Path(r'G:/Project/Heart')
RH = Path(r'G:/Project/Right-Hand')
sys.path.insert(0, str(HEART))
from app.core.config.settings import Settings
from app.infrastructure.providers.model_registry import load_model_registry
ROOT = HEART
tmp = Path(tempfile.mkdtemp(prefix='p17-reg-'))
s = Settings(base_dir=ROOT, data_dir=tmp/'data', db_path=tmp/'data'/'db.sqlite', object_dir=tmp/'data'/'objects', vector_path=tmp/'data'/'vectors.json', harness_dir=ROOT/'configs'/'harness')
reg = load_model_registry(s)
models = [m.model_dump(mode='json', by_alias=True) for m in reg.models]
out = {'version': reg.version or 'v1', 'source': 'local load_model_registry', 'degraded': bool(reg.degraded), 'degradation_reason': reg.degradation_reason, 'routing_enabled': True, 'strategy': 'registry', 'models': models, 'items': models, 'count': len(models)}
fixture = RH/'.right-hand-local'/'functional-mock'/'fixtures'/'registry.json'
backup = RH/'.right-hand-local'/'p17-mock-registry-before.json'
if fixture.exists() and not backup.exists():
    backup.write_text(fixture.read_text(encoding='utf-8'), encoding='utf-8')
for path in (RH/'.right-hand-local'/'p17-heart-registry.json', fixture):
    path.write_text(json.dumps(out, ensure_ascii=False, indent=1), encoding='utf-8')
print('P17_REGISTRY', len(models), 'models; backup:', backup)
