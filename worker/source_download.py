import asyncio
import socket
from ipaddress import IPv6Address, IPv6Network, ip_address
from pathlib import Path

from aiohttp import AsyncResolver, ClientError, ClientSession, ClientTimeout, DummyCookieJar, TCPConnector
from yarl import URL

from errors import ProcessingError

CONNECT_TIMEOUT = 5
DOWNLOAD_TIMEOUT = 60
MAX_REDIRECTS = 3
REDIRECT_STATUS = {301, 302, 303, 307, 308}
TRANSITION_NETWORKS = tuple(
    IPv6Network(prefix) for prefix in ("64:ff9b::/96", "64:ff9b:1::/48", "2001::/32", "2002::/16")
)


def _failure(reason: str) -> ProcessingError:
    return ProcessingError(f"Не удалось скачать файл по ссылке: {reason}")


def _check_address(value: str) -> None:
    address = ip_address(value)
    if isinstance(address, IPv6Address):
        if address.scope_id or any(address in network for network in TRANSITION_NETWORKS):
            raise _failure("адрес недоступен для загрузки")
        address = address.ipv4_mapped or address
    if not address.is_global or address.is_multicast or address.is_reserved:
        raise _failure("адрес недоступен для загрузки")


class PublicResolver(AsyncResolver):
    async def resolve(self, host, port=0, family=socket.AF_INET):
        addresses = await super().resolve(host, port, family)
        for entry in addresses:
            _check_address(entry["host"])
        return addresses


def _validated_url(url: URL) -> URL:
    if (url.scheme not in {"http", "https"} or not url.raw_host
            or url.raw_user is not None or url.raw_password is not None):
        raise _failure("нужна прямая ссылка HTTP или HTTPS")
    if url.port not in {80, 443}:
        raise _failure("разрешены только порты 80 и 443")
    try:
        ip_address(url.raw_host)
    except ValueError:
        return url
    _check_address(url.raw_host)
    return url


async def _write_mp3(response, dest: Path, max_mb: int) -> None:
    max_bytes = max_mb * 1024 * 1024
    if response.content_length is not None and response.content_length > max_bytes:
        raise _failure(f"файл больше {max_mb} МБ")

    size = 0
    with dest.open("wb") as stream:
        async for chunk in response.content.iter_chunked(64 * 1024):
            size += len(chunk)
            if size > max_bytes:
                raise _failure(f"файл больше {max_mb} МБ")
            stream.write(chunk)
    with dest.open("rb") as stream:
        header = stream.read(3)
    if header != b"ID3" and (len(header) < 2 or header[0] != 0xFF or header[1] & 0xE0 != 0xE0):
        raise _failure("содержимое файла не похоже на MP3")


async def _follow_redirects(session: ClientSession, url: URL, dest: Path, max_mb: int) -> None:
    for redirects in range(MAX_REDIRECTS + 1):
        async with session.get(_validated_url(url), allow_redirects=False) as response:
            if response.status not in REDIRECT_STATUS:
                if response.status != 200:
                    raise _failure(f"сервер вернул HTTP {response.status}")
                await _write_mp3(response, dest, max_mb)
                return
            location = response.headers.get("Location")
            if not location or redirects == MAX_REDIRECTS:
                raise _failure("недопустимое перенаправление")
            url = url.join(URL(location))


async def _download(url: str, dest: Path, max_mb: int) -> None:
    resolver = PublicResolver()
    try:
        connector = TCPConnector(resolver=resolver, use_dns_cache=False, force_close=True)
        timeout = ClientTimeout(total=None, connect=CONNECT_TIMEOUT, sock_connect=CONNECT_TIMEOUT)
        async with asyncio.timeout(DOWNLOAD_TIMEOUT), ClientSession(
            connector=connector, timeout=timeout, trust_env=False, cookie_jar=DummyCookieJar(),
            auto_decompress=False, headers={"Accept-Encoding": "identity"},
        ) as session:
            await _follow_redirects(session, URL(url), dest, max_mb)
    finally:
        await resolver.close()


def download_source(url: str, dest: Path, max_mb: int) -> None:
    try:
        with asyncio.Runner(loop_factory=asyncio.SelectorEventLoop) as runner:
            runner.run(_download(url, dest, max_mb))
    except TimeoutError as e:
        raise _failure("превышено время ожидания") from e
    except (ClientError, OSError, ValueError) as e:
        raise _failure("не удалось получить доступ к файлу") from e
