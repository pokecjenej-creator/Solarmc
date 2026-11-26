fn main() {
    #[cfg(windows)]
    {
        let mut res = winresource::WindowsResource::new();
        res.set_icon("icons/icon.ico");

        let version = env!("CARGO_PKG_VERSION");
        res.set("CompanyName", "LilReaper6");
        res.set("ProductName", "Solar Client");
        res.set("FileDescription", "Solar Client");
        res.set("LegalCopyright", "Solar Client by LilReaper6; based on OneClient © 2026 Polyfrost Inc. (GPL-3.0)");
        res.set("OriginalFilename", "SolarClient.exe");
        res.set("InternalName", "SolarClient");
        res.set("FileVersion", version);
        res.set("ProductVersion", version);

        res.compile()
            .expect("failed to embed Windows icon resource");
    }
}
