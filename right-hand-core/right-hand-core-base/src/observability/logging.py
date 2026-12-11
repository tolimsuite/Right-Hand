"""Standard logging configuration for the Right-Hand AI plane."""

import logging

_LOG_FORMAT = "%(asctime)s %(levelname)s %(name)s %(message)s"
_configured = False


def configure_logging() -> None:
    global _configured
    if _configured:
        return
    logging.basicConfig(level=logging.INFO, format=_LOG_FORMAT)
    _configured = True
