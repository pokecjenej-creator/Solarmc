//! Join a friend: start Solar Client on the friend's (or party leader's) version and connect straight to their server
//! with Minecraft's Quick Play (`--quickPlayMultiplayer`, see `oneclient_core::quick_play_address`).
//!
//! Presence is the friends state the Friends page already polls. A friend's game version is only there once the
//! server reports it (`version`, optional); without it the player's own Solar instance (the one picked on Home) is
//! used, and the server decides whether it lets that version in.

use oneclient_core::clusters::Cluster;

use super::{FriendEntry, FriendsState};
use crate::rclient::{self, Mode};

/// Where a friend can be joined: a public server with an address Quick Play accepts, and the game version they play
/// on when it is known.
#[derive(Clone, Debug, PartialEq, Eq)]
pub struct JoinTarget {
    pub name: String,
    pub server: String,
    pub version: Option<String>,
}

/// The friend's server, if they are online on a public multiplayer server (not singleplayer, the menu, Realms, a
/// private/LAN server or a hidden one).
#[must_use]
pub fn joinable(f: &FriendEntry) -> Option<JoinTarget> {
    if !f.online || f.r#where != "multiplayer" {
        return None;
    }
    let server = f.server.as_deref().map(str::trim).filter(|s| oneclient_core::quick_play_address(s))?;
    Some(JoinTarget {
        name: f.name.clone(),
        server: server.to_string(),
        version: f.version.as_deref().map(str::trim).filter(|v| !v.is_empty()).map(str::to_string),
    })
}

/// What following the party leader means right now (after accepting an invite, or from the party block).
#[derive(Clone, Debug, PartialEq, Eq)]
pub enum PartyFollow {
    /// The leader is on a public server: join it.
    Join(JoinTarget),
    /// The leader is online but not on a server you can join (menu, singleplayer, private or hidden).
    NotOnServer(String),
    /// You lead the party, or there is no party.
    Nothing,
}

/// The party leader's server: their live presence when they are your friend, else the server the party last saw them
/// on (the server only shares it when the leader doesn't hide their server).
#[must_use]
pub fn party_follow(s: &FriendsState) -> PartyFollow {
    let Some(party) = &s.party else { return PartyFollow::Nothing };
    if party.leader == s.me.uuid {
        return PartyFollow::Nothing;
    }
    let leader_name = party
        .members
        .iter()
        .find(|m| m.uuid == party.leader)
        .map(|m| m.name.clone())
        .unwrap_or_default();
    if let Some(friend) = s.friends.iter().find(|f| f.uuid == party.leader) {
        return match joinable(friend) {
            Some(target) => PartyFollow::Join(target),
            None => PartyFollow::NotOnServer(friend.name.clone()),
        };
    }
    match party.server.as_deref().map(str::trim).filter(|s| oneclient_core::quick_play_address(s)) {
        Some(server) => PartyFollow::Join(JoinTarget { name: leader_name, server: server.to_string(), version: None }),
        None => PartyFollow::NotOnServer(leader_name),
    }
}

/// What pressing Join does.
#[derive(Clone, Debug, PartialEq, Eq)]
pub enum JoinPlan {
    /// Start this instance and connect.
    Launch(i64),
    /// A game is already open (or starting): joining has to happen from in game.
    Running,
    /// The friend plays a version you have no Solar instance for.
    Missing(String),
    /// You have no Solar instance at all.
    NoInstance,
}

/// An instance that runs Solar Client: the Solar Client mode instance or one of the per-version Solar instances.
#[must_use]
pub fn is_solar(cluster: &Cluster) -> bool {
    Mode::of(cluster) == Some(Mode::Rclient) || rclient::is_solar_version_instance(cluster)
}

/// Picks the instance to join with. `active` is every instance with a game open or starting; `preferred` is the
/// instance picked on Home (used when the friend's version isn't known).
#[must_use]
pub fn plan(clusters: &[Cluster], active: &[i64], version: Option<&str>, preferred: Option<i64>) -> JoinPlan {
    if !active.is_empty() {
        return JoinPlan::Running;
    }
    let solar: Vec<&Cluster> = clusters.iter().filter(|c| is_solar(c)).collect();
    let pick = match version {
        Some(version) => {
            let mut matching: Vec<&Cluster> = solar.iter().copied().filter(|c| c.mc_version == version).collect();
            // the Solar Client mode instance first (it has the full Solar pack), then the most recently played
            matching.sort_by_key(|c| (Mode::of(c) != Some(Mode::Rclient), std::cmp::Reverse(c.last_played)));
            match matching.first() {
                Some(c) => c.id,
                None => return JoinPlan::Missing(version.to_string()),
            }
        }
        None => match preferred
            .and_then(|id| solar.iter().find(|c| c.id == id))
            .or_else(|| solar.iter().find(|c| Mode::of(c) == Some(Mode::Rclient)))
            .or_else(|| solar.first())
        {
            Some(c) => c.id,
            None => return JoinPlan::NoInstance,
        },
    };
    JoinPlan::Launch(pick)
}

/// Whether Solar Client can make an instance for `version` (it ships the Solar mod for it).
#[must_use]
pub fn installable(version: &str) -> bool {
    version == rclient::RCLIENT_MC || rclient::mod_jar_for(version).is_some()
}

#[cfg(test)]
mod tests {
    use super::*;
    use crate::solar_social::{MeRef, PartyMember, PartyState};
    use crate::view::onboarding::test_support::cluster;
    use oneclient_db::models::ClusterKind;

    fn friend(r#where: &str, server: Option<&str>, version: Option<&str>) -> FriendEntry {
        FriendEntry {
            uuid: "22".repeat(16),
            name: "Pepa".into(),
            online: r#where != "offline",
            r#where: r#where.into(),
            server: server.map(Into::into),
            version: version.map(Into::into),
            last_seen: None,
        }
    }

    fn solar(id: i64, version: &str) -> Cluster {
        let mut c = cluster(id);
        c.mc_version = version.into();
        c
    }

    fn pack(id: i64) -> Cluster {
        let mut c = solar(id, rclient::RCLIENT_MC);
        c.kind = ClusterKind::Modded;
        c.user_created = true;
        c.tags = vec!["rc:pack@26.2".into()];
        c
    }

    fn state(leader: &str, friends: Vec<FriendEntry>, server: Option<&str>) -> FriendsState {
        FriendsState {
            me: MeRef { uuid: "11".repeat(16), name: "Me".into() },
            friends,
            incoming: vec![],
            outgoing: vec![],
            party: Some(PartyState {
                id: 7,
                leader: leader.into(),
                server: server.map(Into::into),
                members: vec![
                    PartyMember { uuid: leader.into(), name: "Boss".into(), online: true },
                    PartyMember { uuid: "11".repeat(16), name: "Me".into(), online: true },
                ],
                invited: vec![],
            }),
            invites: vec![],
        }
    }

    #[test]
    fn only_public_multiplayer_friends_are_joinable() {
        let target = joinable(&friend("multiplayer", Some("mc.hypixel.net"), Some("1.8.9"))).unwrap();
        assert_eq!(target.server, "mc.hypixel.net");
        assert_eq!(target.version.as_deref(), Some("1.8.9"));
        assert_eq!(joinable(&friend("multiplayer", Some("mc.hypixel.net"), None)).unwrap().version, None);
        for (w, s) in [("singleplayer", None), ("menu", None), ("realms", None), ("private", None), ("hidden", None)] {
            assert_eq!(joinable(&friend(w, s, None)), None, "{w}");
        }
        assert_eq!(joinable(&friend("multiplayer", None, None)), None);
        // an IPv6 literal can't go through Quick Play's single argument safely
        assert_eq!(joinable(&friend("multiplayer", Some("[2001:db8::1]"), None)), None);
        let mut offline = friend("multiplayer", Some("mc.hypixel.net"), None);
        offline.online = false;
        assert_eq!(joinable(&offline), None);
    }

    #[test]
    fn version_picks_the_matching_solar_instance() {
        let clusters = vec![pack(1), solar(2, "1.8.9"), solar(3, "1.21.11")];
        assert_eq!(plan(&clusters, &[], Some("1.8.9"), Some(3)), JoinPlan::Launch(2));
        // the Solar Client mode instance wins over OneClient's own instance of the same version
        let clusters = vec![solar(4, rclient::RCLIENT_MC), pack(1)];
        assert_eq!(plan(&clusters, &[], Some(rclient::RCLIENT_MC), None), JoinPlan::Launch(1));
        assert_eq!(plan(&clusters, &[], Some("1.12.2"), None), JoinPlan::Missing("1.12.2".into()));
    }

    #[test]
    fn unknown_version_uses_the_home_pick_then_solar_client() {
        let clusters = vec![solar(2, "1.8.9"), pack(1)];
        assert_eq!(plan(&clusters, &[], None, Some(2)), JoinPlan::Launch(2));
        assert_eq!(plan(&clusters, &[], None, None), JoinPlan::Launch(1));
        // a non-Solar pick (a clean Fabric instance) is skipped
        let mut clean = solar(9, "1.20.4");
        clean.user_created = true;
        clean.kind = ClusterKind::Modded;
        assert_eq!(plan(&[clean.clone(), pack(1)], &[], None, Some(9)), JoinPlan::Launch(1));
        assert_eq!(plan(&[clean], &[], None, Some(9)), JoinPlan::NoInstance);
    }

    #[test]
    fn an_open_game_blocks_joining() {
        assert_eq!(plan(&[pack(1)], &[5], Some(rclient::RCLIENT_MC), None), JoinPlan::Running);
    }

    #[test]
    fn party_follows_the_leaders_live_presence() {
        let boss = "33".repeat(16);
        let mut f = friend("multiplayer", Some("play.example.org"), Some("1.21.11"));
        f.uuid = boss.clone();
        f.name = "Boss".into();
        let s = state(&boss, vec![f.clone()], Some("old.example.org"));
        match party_follow(&s) {
            PartyFollow::Join(t) => {
                assert_eq!(t.server, "play.example.org");
                assert_eq!(t.version.as_deref(), Some("1.21.11"));
            }
            other => panic!("{other:?}"),
        }
        f.r#where = "singleplayer".into();
        f.server = None;
        assert_eq!(party_follow(&state(&boss, vec![f], Some("old.example.org"))), PartyFollow::NotOnServer("Boss".into()));
        // a leader you aren't friends with: the party's last known server
        match party_follow(&state(&boss, vec![], Some("old.example.org"))) {
            PartyFollow::Join(t) => assert_eq!((t.name.as_str(), t.server.as_str(), t.version), ("Boss", "old.example.org", None)),
            other => panic!("{other:?}"),
        }
        assert_eq!(party_follow(&state(&boss, vec![], None)), PartyFollow::NotOnServer("Boss".into()));
        assert_eq!(party_follow(&state(&"11".repeat(16), vec![], Some("x.net"))), PartyFollow::Nothing);
    }

    #[test]
    fn installable_versions_are_the_solar_ones() {
        assert!(installable("1.8.9"));
        assert!(installable(rclient::RCLIENT_MC));
        assert!(!installable("1.19.4"));
    }
}
