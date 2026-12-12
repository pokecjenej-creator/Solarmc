//! Solar: asks a Minecraft server how many players are on and how fast it answers (the multiplayer
//! screen's "server list ping"), for the partner server cards on Home.

use std::time::{Duration, Instant};

use tokio::io::{AsyncReadExt, AsyncWriteExt};
use tokio::net::TcpStream;

const TIMEOUT: Duration = Duration::from_secs(4);
const MAX_REPLY: usize = 256 * 1024;

#[derive(Clone, Debug, PartialEq, Eq)]
pub struct ServerStatus {
    pub online: u32,
    pub max: u32,
    pub ping_ms: u32,
}

/// `host` or `host:port` (25565 when left out).
#[must_use]
pub fn split_address(address: &str) -> (String, u16) {
    match address.rsplit_once(':') {
        Some((host, port)) if !host.is_empty() => match port.parse() {
            Ok(port) => (host.to_string(), port),
            Err(_) => (address.to_string(), 25565),
        },
        _ => (address.to_string(), 25565),
    }
}

fn put_varint(out: &mut Vec<u8>, mut value: i32) {
    loop {
        let mut byte = (value & 0x7F) as u8;
        value = ((value as u32) >> 7) as i32;
        if value != 0 {
            byte |= 0x80;
        }
        out.push(byte);
        if value == 0 {
            return;
        }
    }
}

/// A varint at the start of `bytes`: its value and how many bytes it took.
fn get_varint(bytes: &[u8]) -> Option<(i32, usize)> {
    let mut value: u32 = 0;
    for (i, b) in bytes.iter().enumerate().take(5) {
        value |= u32::from(b & 0x7F) << (7 * i);
        if b & 0x80 == 0 {
            return Some((value as i32, i + 1));
        }
    }
    None
}

fn packet(body: &[u8]) -> Vec<u8> {
    let mut out = Vec::with_capacity(body.len() + 5);
    put_varint(&mut out, body.len() as i32);
    out.extend_from_slice(body);
    out
}

/// The handshake (next state: status) and the status request.
fn status_request(host: &str, port: u16) -> Vec<u8> {
    let mut hs = vec![0x00];
    put_varint(&mut hs, -1);
    put_varint(&mut hs, host.len() as i32);
    hs.extend_from_slice(host.as_bytes());
    hs.extend_from_slice(&port.to_be_bytes());
    put_varint(&mut hs, 1);
    let mut out = packet(&hs);
    out.extend_from_slice(&packet(&[0x00]));
    out
}

/// Player counts from the server's status JSON.
#[must_use]
pub fn parse_status(json: &str) -> Option<(u32, u32)> {
    let v: serde_json::Value = serde_json::from_str(json).ok()?;
    let players = v.get("players")?;
    let online = players.get("online")?.as_u64()?;
    let max = players.get("max").and_then(serde_json::Value::as_u64).unwrap_or(0);
    Some((online.min(u64::from(u32::MAX)) as u32, max.min(u64::from(u32::MAX)) as u32))
}

/// Pings `address`; None when it doesn't answer in time or answers with something else.
pub async fn ping_server(address: &str) -> Option<ServerStatus> {
    tokio::time::timeout(TIMEOUT, ping(address)).await.ok().flatten()
}

async fn ping(address: &str) -> Option<ServerStatus> {
    let (host, port) = split_address(address.trim());
    let started = Instant::now();
    let mut stream = TcpStream::connect((host.as_str(), port)).await.ok()?;
    let ping_ms = started.elapsed().as_millis().min(u128::from(u32::MAX)) as u32;
    stream.set_nodelay(true).ok();
    stream.write_all(&status_request(&host, port)).await.ok()?;

    let mut buf = Vec::new();
    let mut chunk = [0u8; 4096];
    loop {
        if let Some((len, used)) = get_varint(&buf) {
            let len = usize::try_from(len).ok()?;
            if len > MAX_REPLY {
                return None;
            }
            if buf.len() >= used + len {
                let body = &buf[used..used + len];
                let (id, a) = get_varint(body)?;
                if id != 0 {
                    return None;
                }
                let (slen, b) = get_varint(&body[a..])?;
                let json = body.get(a + b..a + b + usize::try_from(slen).ok()?)?;
                let (online, max) = parse_status(&String::from_utf8_lossy(json))?;
                return Some(ServerStatus { online, max, ping_ms });
            }
        }
        let n = stream.read(&mut chunk).await.ok()?;
        if n == 0 || buf.len() > MAX_REPLY {
            return None;
        }
        buf.extend_from_slice(&chunk[..n]);
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn addresses_with_and_without_a_port() {
        assert_eq!(split_address("mc.hypixel.net"), ("mc.hypixel.net".into(), 25565));
        assert_eq!(split_address("play.example.org:25570"), ("play.example.org".into(), 25570));
        assert_eq!(split_address("odd:port"), ("odd:port".into(), 25565));
    }

    #[test]
    fn varints_round_trip() {
        for v in [0, 1, 127, 128, 255, 25565, 2_097_151, -1] {
            let mut out = Vec::new();
            put_varint(&mut out, v);
            assert_eq!(get_varint(&out), Some((v, out.len())), "{v}");
        }
        assert_eq!(get_varint(&[0x80]), None);
    }

    #[test]
    fn the_handshake_asks_for_the_status() {
        let req = status_request("a.b", 25565);
        // [len][0x00 id][-1 protocol: 5 bytes][3 "a.b"][port][1] then [1][0x00]
        assert_eq!(req[1], 0x00);
        assert_eq!(&req[7..11], b"\x03a.b");
        assert_eq!(&req[11..13], &25565u16.to_be_bytes());
        assert_eq!(&req[req.len() - 2..], &[0x01, 0x00]);
    }

    #[test]
    fn player_counts_come_from_the_json() {
        let json = r#"{"version":{"name":"1.21","protocol":767},"players":{"max":200,"online":37},"description":"Hi"}"#;
        assert_eq!(parse_status(json), Some((37, 200)));
        assert_eq!(parse_status("{}"), None);
    }

    #[tokio::test]
    async fn a_fake_server_answers_with_its_players() {
        let listener = tokio::net::TcpListener::bind("127.0.0.1:0").await.unwrap();
        let port = listener.local_addr().unwrap().port();
        tokio::spawn(async move {
            let (mut sock, _) = listener.accept().await.unwrap();
            let mut scratch = [0u8; 256];
            let _ = sock.read(&mut scratch).await;
            let json = br#"{"players":{"max":100,"online":12}}"#;
            let mut body = vec![0x00];
            put_varint(&mut body, json.len() as i32);
            body.extend_from_slice(json);
            sock.write_all(&packet(&body)).await.unwrap();
        });
        let status = ping_server(&format!("127.0.0.1:{port}")).await.unwrap();
        assert_eq!((status.online, status.max), (12, 100));
    }

    #[tokio::test]
    async fn nobody_listening_gives_nothing() {
        let listener = tokio::net::TcpListener::bind("127.0.0.1:0").await.unwrap();
        let port = listener.local_addr().unwrap().port();
        drop(listener);
        assert_eq!(ping_server(&format!("127.0.0.1:{port}")).await, None);
    }
}
