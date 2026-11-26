pub const WINDOW_APP_ID: &str = "rclient_app";
pub const WINDOW_TITLE: &str = "Solar Client";

/// Rclient update signing key (public half; the private key stays on the release PC).
pub const UPDATER_PUBKEY: &str = "dW50cnVzdGVkIGNvbW1lbnQ6IG1pbmlzaWduIHB1YmxpYyBrZXk6IENBRUIwNTA1MDY5RTE2QjUKUldTMUZwNEdCUVhyeWpqd1k2Tm5QMGZTSTZmbkpIbkZybWxWWVFQNGVqay9BdmZjbmlPNlV6OVUK";
/// Personal update check: the server answers with the newest release meant for this player
/// (everyone, admins, a tag like "Beta tester", or one player), or 204 when there is none.
pub const UPDATER_ENDPOINT: &str = "https://ovuqtzkvkpfdubvoejvx.supabase.co/functions/v1/rclient?action=update&target={{target}}&arch={{arch}}&current_version={{current_version}}";
/// Where the current installer lives (shown when an install can't update itself).
pub const RELEASES_URL: &str =
    "https://ovuqtzkvkpfdubvoejvx.supabase.co/storage/v1/object/public/rclient-updates/SolarClient-Setup.exe";
