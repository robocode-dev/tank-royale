"""Pytest configuration for local test utilities import path and global timeout."""

from __future__ import annotations

import sys
import os
from pathlib import Path

import pytest

TESTS_DIR = Path(__file__).resolve().parent
if str(TESTS_DIR) not in sys.path:
    sys.path.insert(0, str(TESTS_DIR))


_exit_status: int | None = None  # unknown until a test session has finished


@pytest.hookimpl(trylast=True)
def pytest_sessionfinish(exitstatus):
    global _exit_status
    _exit_status = int(exitstatus)


@pytest.hookimpl(trylast=True)
def pytest_unconfigure():
    """
    Force Python to exit after the tests complete, with the status pytest arrived at.

    This is necessary because asyncio's default ThreadPoolExecutor and
    websockets library create threads that don't shut down cleanly,
    causing pytest to hang after all tests pass.

    Using os._exit() bypasses Python's normal shutdown sequence which
    waits for all non-daemon threads to complete. It also skips flushing,
    so the output is flushed first.

    Without a finished session, pytest exits with its own failure status.
    """
    if _exit_status is None:
        return
    sys.stdout.flush()
    sys.stderr.flush()
    os._exit(_exit_status)


# Note: Global timeout of 10 seconds is configured in pyproject.toml
# [tool.pytest.ini_options] timeout = 10
# This prevents tests from hanging indefinitely.

