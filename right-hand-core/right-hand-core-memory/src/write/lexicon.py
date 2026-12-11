"""Deterministic tokenization and similarity primitives shared by extraction, dedup, and recall."""

import hashlib
import math
import re
from collections.abc import Iterable, Sequence

from write.atoms import MemoryAtom
from write.store import MemoryEntry

VECTOR_DIMENSIONS = 256

NEGATION_PATTERN = re.compile(r"\b(?:not|never|no|none|cannot|can't|don't|dont|doesn't|isn't|won't)\b")
_TOKEN_PATTERN = re.compile(r"[a-z0-9]+|[\u4e00-\u9fff]")

STOPWORDS = frozenset(
    """
    a an the and or but if then than so because as of at by for with about into over
    after before between during to from up down in out on off again further once here
    there when where why how all any both each few more most other some such only own
    same too very can could will would shall may might just now is are was were be
    been being have has had having do does did doing done it its this that these those
    i me my mine we us our ours you your he him his she her hers they them their what
    which who whom am also get got really actually please thanks ok okay don doesn isn
    won t s
    """.split()
)


def tokens(text: str) -> list[str]:
    return _TOKEN_PATTERN.findall(text.lower())


def content_tokens(text: str) -> list[str]:
    return [token for token in tokens(text) if token not in STOPWORDS]


def content_terms(text: str) -> set[str]:
    return set(content_tokens(text))


def text_of(record: MemoryEntry | MemoryAtom) -> str:
    return record.content if isinstance(record, MemoryAtom) else record.message


def jaccard(left: Iterable[str], right: Iterable[str]) -> float:
    left_terms = set(left)
    right_terms = set(right)
    if not left_terms or not right_terms:
        return 0.0
    return len(left_terms & right_terms) / len(left_terms | right_terms)


def contains_negation(text: str) -> bool:
    return NEGATION_PATTERN.search(text.lower()) is not None


def hashed_vector(text: str, *, dimensions: int = VECTOR_DIMENSIONS) -> list[float]:
    vector = [0.0] * dimensions
    for token in content_tokens(text):
        digest = hashlib.blake2b(token.encode("utf-8"), digest_size=8).digest()
        vector[int.from_bytes(digest, "big") % dimensions] += 1.0
    return vector


def cosine(left: Sequence[float], right: Sequence[float]) -> float:
    left_norm = math.sqrt(sum(value * value for value in left))
    right_norm = math.sqrt(sum(value * value for value in right))
    if left_norm == 0.0 or right_norm == 0.0:
        return 0.0
    dot = sum(left_value * right_value for left_value, right_value in zip(left, right))
    return dot / (left_norm * right_norm)
