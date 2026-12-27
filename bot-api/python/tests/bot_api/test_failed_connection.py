"""The message about a failed connection tells the address and the reason, and never the secret."""
import socket
import ssl
import threading
from unittest.mock import patch

import pytest
import trustme

from robocode_tank_royale.bot_api import BaseBot, BotException, BotInfo

pytestmark = pytest.mark.RCV_003

SECRET = "the-secret-of-the-server"


def _error_for(url: str) -> BotException:
    bot = BaseBot(BotInfo(name="Test", version="1.0", authors=["Author"]), url, SECRET)
    with pytest.raises(BotException) as error:
        bot.start()
    return error.value


def test_rcv003_integration_negative_tells_that_the_server_does_not_answer():
    with socket.socket() as unused:
        unused.bind(("127.0.0.1", 0))
        url = f"ws://127.0.0.1:{unused.getsockname()[1]}"

    error = _error_for(url)

    assert isinstance(error.cause, OSError)
    assert url in str(error)
    assert str(error.cause) in str(error)  # the text comes from the operating system in its own language
    assert SECRET not in str(error)


def test_rcv003_integration_negative_names_an_error_that_has_no_text():
    with patch(
        "robocode_tank_royale.bot_api.internal.base_bot_internals.WebSocketHandler.connect", side_effect=TimeoutError()
    ):
        error = _error_for("ws://localhost:7654")

    assert "(TimeoutError)" in str(error)


def test_rcv003_integration_negative_tells_that_the_certificate_is_not_trusted():
    context = ssl.SSLContext(ssl.PROTOCOL_TLS_SERVER)
    trustme.CA().issue_cert("localhost").configure_cert(context)
    with socket.create_server(("127.0.0.1", 0)) as server:

        def accept():
            try:
                client, _ = server.accept()
                context.wrap_socket(client, server_side=True).close()
            except OSError:
                pass  # the bot does not trust the certificate

        threading.Thread(target=accept, daemon=True).start()
        url = f"wss://localhost:{server.getsockname()[1]}"
        error = _error_for(url)

    assert isinstance(error.cause, ssl.SSLCertVerificationError)
    assert url in str(error)
    assert "certificate" in str(error).lower()
    assert SECRET not in str(error)
