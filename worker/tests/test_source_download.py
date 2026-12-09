import asyncio
from unittest.mock import AsyncMock, Mock

import pytest
from aiohttp import AsyncResolver
from yarl import URL

from errors import ProcessingError
from source_download import PublicResolver, _follow_redirects, _validated_url


class Response:
    def __init__(self, chunks=(), status=200, location=None, length=None):
        self.chunks = chunks
        self.content = self
        self.status = status
        self.headers = {"Location": location} if location else {}
        self.content_length = length

    async def iter_chunked(self, size):
        for chunk in self.chunks:
            yield chunk

    async def __aenter__(self):
        return self

    async def __aexit__(self, *exc):
        return None


@pytest.mark.parametrize("url", [
    "https://127.0.0.1/song.mp3",
    "http://169.254.169.254/song.mp3",
    "http://[::1]/song.mp3",
    "http://[::ffff:10.0.0.1]/song.mp3",
    "http://[64:ff9b::a9fe:a9fe]/song.mp3",
    "http://example.com:8080/song.mp3",
    "https://user:password@example.com/song.mp3",
    "file:///song.mp3",
])
def test_rejects_non_public_or_disallowed_urls(url):
    with pytest.raises(ProcessingError):
        _validated_url(URL(url))


def test_resolver_checks_every_resolved_address(monkeypatch):
    resolved = [{"host": "8.8.8.8"}, {"host": "10.0.0.2"}]
    monkeypatch.setattr(AsyncResolver, "resolve", AsyncMock(return_value=resolved))

    async def resolve():
        resolver = PublicResolver()
        try:
            return await resolver.resolve("example.com", 443)
        finally:
            await resolver.close()

    with asyncio.Runner(loop_factory=asyncio.SelectorEventLoop) as runner:
        with pytest.raises(ProcessingError, match="адрес недоступен"):
            runner.run(resolve())


def test_follows_relative_redirect_and_streams_mp3(tmp_path):
    session = Mock()
    session.get.side_effect = [
        Response(status=302, location="/song.mp3"),
        Response((b"ID", b"3audio")),
    ]
    target = tmp_path / "source.mp3"
    asyncio.run(_follow_redirects(session, URL("https://example.com/start"), target, 1))
    assert target.read_bytes() == b"ID3audio"
    assert [str(call.args[0]) for call in session.get.call_args_list] == [
        "https://example.com/start", "https://example.com/song.mp3",
    ]
    assert all(call.kwargs == {"allow_redirects": False} for call in session.get.call_args_list)


def test_blocks_private_destination_before_following_redirect(tmp_path):
    session = Mock()
    session.get.return_value = Response(status=302, location="http://127.0.0.1/song.mp3")
    with pytest.raises(ProcessingError, match="адрес недоступен"):
        asyncio.run(_follow_redirects(session, URL("https://example.com/start"), tmp_path / "source.mp3", 1))
    session.get.assert_called_once()


def test_rejects_more_than_three_redirects(tmp_path):
    session = Mock()
    session.get.return_value = Response(status=302, location="/next")
    with pytest.raises(ProcessingError, match="перенаправление"):
        asyncio.run(_follow_redirects(session, URL("https://example.com/start"), tmp_path / "source.mp3", 1))
    assert session.get.call_count == 4


@pytest.mark.parametrize(("response", "error"), [
    (Response(length=1024 * 1024 + 1), "файл больше 1 МБ"),
    (Response((b"ID3", b"\x00" * (1024 * 1024))), "файл больше 1 МБ"),
    (Response((b"<html>not audio</html>",)), "не похоже на MP3"),
    (Response(status=404), "HTTP 404"),
])
def test_rejects_invalid_downloads(tmp_path, response, error):
    session = Mock()
    session.get.return_value = response
    with pytest.raises(ProcessingError, match=error):
        asyncio.run(_follow_redirects(session, URL("https://example.com/song.mp3"), tmp_path / "source.mp3", 1))
