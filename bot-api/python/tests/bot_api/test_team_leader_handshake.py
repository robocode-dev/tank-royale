"""TR-API-TCK-027: the handshake says that a bot is the leader of its team."""
import json

import pytest

from robocode_tank_royale.bot_api import BotInfo
from robocode_tank_royale.bot_api.internal.bot_handshake_factory import BotHandshakeFactory
from robocode_tank_royale.bot_api.internal.json_util import to_json


def is_team_leader_in_handshake():
    """What is sent to the server, or None when the field is left out."""
    info = BotInfo(name="Bot", version="1.0", authors=["Author"])
    sent = json.loads(to_json(BotHandshakeFactory.create("session", info, False, None)))
    assert sent.get("isTeamLeader", False) is not None
    return sent.get("isTeamLeader")


@pytest.mark.TEAM_003
def test_team003_unit_positive_tck027_leader_says_so(monkeypatch):
    monkeypatch.setenv("TEAM_LEADER", "true")
    assert is_team_leader_in_handshake() is True


@pytest.mark.TEAM_003
def test_team003_unit_negative_tck027_other_bots_leave_it_out(monkeypatch):
    monkeypatch.delenv("TEAM_LEADER", raising=False)
    assert is_team_leader_in_handshake() is None
    monkeypatch.setenv("TEAM_LEADER", "false")
    assert is_team_leader_in_handshake() is None
