fn main() {
    // When the bundled Solar mod jars last changed: a mod hot-fix published before this is older than the
    // bundled jar and is ignored (src/solar_mods.rs). Rerun only when the jars change, so it stays stable.
    println!("cargo:rerun-if-changed=rclient");
    println!("cargo:rerun-if-changed=build.rs");
    let now = std::time::SystemTime::now()
        .duration_since(std::time::UNIX_EPOCH)
        .map(|d| d.as_secs())
        .unwrap_or(0);
    println!("cargo:rustc-env=SOLAR_BUNDLE_TIME={now}");

    // cfg(windows) in a build script is the HOST; also check the TARGET so a Linux build made on
    // Windows (cargo zigbuild) doesn't try to embed a Windows resource
    #[cfg(windows)]
    if std::env::var("CARGO_CFG_TARGET_OS").as_deref() == Ok("windows") {
        let mut res = winresource::WindowsResource::new();
        res.set_icon("icons/icon.ico");

        let version = env!("CARGO_PKG_VERSION");
        res.set("CompanyName", "LilReaper6");
        res.set("ProductName", "Solar Client");
        res.set("FileDescription", "Solar Client");
        res.set("LegalCopyright", "Solar Client by LilReaper6. Includes OneClient code © 2026 Polyfrost Inc. (GPL-3.0)");
        res.set("OriginalFilename", "SolarClient.exe");
        res.set("InternalName", "SolarClient");
        res.set("FileVersion", version);
        res.set("ProductVersion", version);

        res.compile()
            .expect("failed to embed Windows icon resource");
    }
}
