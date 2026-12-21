pub const WINDOW_APP_ID: &str = "rclient_app";
pub const WINDOW_TITLE: &str = "Solar Client";

/// Rclient update signing key (public half; the private key stays on the release PC).
pub const UPDATER_PUBKEY: &str = "dW50cnVzdGVkIGNvbW1lbnQ6IG1pbmlzaWduIHB1YmxpYyBrZXk6IDk2MEQ2QTFDRDlBMUNDOTMKUldTVHpLSFpIR29ObHZCb1h3SXRGVmZaSGljdnZndDY2RnNKNUk3ak9QMk4yc2hYL0tPRm95YnkK";
/// Personal update check: the server answers with the newest release meant for this player
/// (everyone, admins, a tag like "Beta tester", or one player), or 204 when there is none.
pub const UPDATER_ENDPOINT: &str = "https://api.solarmc.fun/?action=update&target={{target}}&arch={{arch}}&current_version={{current_version}}";
/// Where the current installer lives (shown when an install can't update itself).
pub const RELEASES_URL: &str =
    "https://api.solarmc.fun/storage/v1/object/public/rclient-updates/SolarClient-Setup.exe";
