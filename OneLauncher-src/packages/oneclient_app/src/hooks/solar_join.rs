//! Join friend / follow the party leader from the launcher (see `solar_social::join`).

use crate::hooks::Actions;
use crate::launcher;
use crate::solar_social::join::{self, JoinPlan, JoinTarget};

/// What pressing Join did, for the Friends page to show.
#[derive(Clone, Debug, PartialEq, Eq)]
pub enum JoinOutcome {
    /// The game is starting and will connect to the friend's server.
    Launched(JoinTarget),
    /// A game is already open.
    Running(JoinTarget),
    /// No Solar instance for the friend's version; `installable` when Solar Client offers that version.
    Missing { target: JoinTarget, version: String, installable: bool },
    /// No Solar instance at all (the launcher hasn't finished setting them up).
    NoInstance,
    Failed(String),
}

impl Actions {
    /// Starts Solar Client on the target's version (or `preferred`, the Home pick, when the version isn't known) and
    /// connects to their server. With `install`, first makes any missing Solar instance (bundle sync + Solar modes).
    pub async fn join_friend(&self, target: JoinTarget, preferred: Option<i64>, install: bool) -> JoinOutcome {
        if install {
            self.sync_bundles_now().await;
        }
        let state = match launcher::state() {
            Ok(state) => state,
            Err(err) => return JoinOutcome::Failed(format!("{err:#}")),
        };
        let clusters = match launcher::off_ui(async move { state.clusters.list().await }).await {
            Ok(clusters) => clusters,
            Err(err) => return JoinOutcome::Failed(format!("{err:#}")),
        };
        let active: Vec<i64> = {
            let station = self.station();
            let app = station.peek();
            clusters
                .iter()
                .map(|c| c.id)
                .filter(|id| app.game.is_active(*id) || app.game.is_launch_pending(*id))
                .collect()
        };
        match join::plan(&clusters, &active, target.version.as_deref(), preferred) {
            JoinPlan::Launch(cluster_id) => {
                tracing::info!(cluster_id, "joining a friend's server");
                self.launch_cluster_to_server(cluster_id, &target.server);
                JoinOutcome::Launched(target)
            }
            JoinPlan::Running => JoinOutcome::Running(target),
            JoinPlan::Missing(version) => JoinOutcome::Missing {
                installable: join::installable(&version),
                target,
                version,
            },
            JoinPlan::NoInstance => JoinOutcome::NoInstance,
        }
    }
}
