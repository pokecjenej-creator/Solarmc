//! Solar: the multiplayer server you played on last, for Home's "Rejoin" button. Minecraft logs
//! `Connecting to <host>, <port>` each time it joins a server; the newest one in `logs/latest.log` wins
//! and is kept in `.solar_last_server`, since the next game start overwrites the log.

use std::path::Path;

use super::launch::quick_play_address;

const REMEMBERED: &str = ".solar_last_server";

/// The last server joined in a Minecraft log, as `host` (default port) or `host:port`.
#[must_use]
pub fn last_server_in_log(log: &str) -> Option<String> {
    log.lines().rev().find_map(|line| {
        let (_, rest) = line.split_once("Connecting to ")?;
        let (host, port) = rest.trim().split_once(", ")?;
        let host = host.trim();
        let port: u16 = port.trim().parse().ok()?;
        let address = if port == 25565 { host.to_string() } else { format!("{host}:{port}") };
        quick_play_address(&address).then_some(address)
    })
}

/// The last server played on from `game_dir`: from the newest log, else the one remembered from an
/// earlier game. Remembers a newly found one.
pub async fn last_server(game_dir: &Path) -> Option<String> {
    let remembered = game_dir.join(REMEMBERED);
    if let Ok(bytes) = tokio::fs::read(game_dir.join("logs").join("latest.log")).await
        && let Some(found) = last_server_in_log(&String::from_utf8_lossy(&bytes))
    {
        let known = tokio::fs::read_to_string(&remembered).await.unwrap_or_default();
        if known.trim() != found {
            let _ = tokio::fs::write(&remembered, &found).await;
        }
        return Some(found);
    }
    let known = tokio::fs::read_to_string(&remembered).await.ok()?;
    let known = known.trim();
    quick_play_address(known).then(|| known.to_string())
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn the_newest_join_wins() {
        let log = "[12:00:01] [Render thread/INFO]: Connecting to mc.hypixel.net, 25565\n\
                   [12:30:00] [Render thread/INFO]: Connecting to play.example.org, 25570\n\
                   [12:31:00] [Render thread/INFO]: Stopping!\n";
        assert_eq!(last_server_in_log(log).as_deref(), Some("play.example.org:25570"));
    }

    #[test]
    fn the_default_port_is_left_out() {
        let log = "[Render thread/INFO]: Connecting to mc.hypixel.net, 25565";
        assert_eq!(last_server_in_log(log).as_deref(), Some("mc.hypixel.net"));
    }

    #[test]
    fn no_join_or_a_bad_address_gives_nothing() {
        assert_eq!(last_server_in_log("[Render thread/INFO]: Loaded 12 recipes"), None);
        assert_eq!(last_server_in_log("Connecting to evil --demo, 25565"), None);
        assert_eq!(last_server_in_log("Connecting to host, notaport"), None);
    }

    #[tokio::test]
    async fn a_join_is_remembered_after_the_log_is_replaced() {
        let dir = std::env::temp_dir().join(format!("solar-last-server-{}", std::process::id()));
        let logs = dir.join("logs");
        tokio::fs::create_dir_all(&logs).await.unwrap();
        tokio::fs::write(logs.join("latest.log"), "Connecting to mc.hypixel.net, 25565\n").await.unwrap();
        assert_eq!(last_server(&dir).await.as_deref(), Some("mc.hypixel.net"));
        tokio::fs::write(logs.join("latest.log"), "Stopping!\n").await.unwrap();
        assert_eq!(last_server(&dir).await.as_deref(), Some("mc.hypixel.net"));
        let _ = tokio::fs::remove_dir_all(&dir).await;
    }
}
