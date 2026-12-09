// Shared by the website's pages: where the downloads live, which system the visitor has, and the release list.
// Releases come live from the Solar server (every version an admin releases to everyone shows up by itself).
const Solar = (() => {
  const FILES = "https://api.solarmc.fun/storage/v1/object/public/rclient-updates";
  const API = "https://api.solarmc.fun/?action=releases";

  // stable download names: the server points them at the newest release for everyone
  const DOWNLOADS = {
    windows: [{ label: "Download for Windows", note: "Installer (.exe), Windows 10 and 11", url: `${FILES}/SolarClient-Setup.exe` }],
    macos: [
      { label: "Download for Apple Silicon", note: "M1, M2, M3, M4 Macs (.dmg)", url: `${FILES}/SolarClient-aarch64.dmg` },
      { label: "Download for Intel Mac", note: "Older Macs (.dmg)", url: `${FILES}/SolarClient-x86_64.dmg` },
    ],
    linux: [
      { label: "Download AppImage", note: "Any distro, updates itself", url: `${FILES}/SolarClient-x86_64.AppImage` },
      { label: "Download .deb", note: "Ubuntu, Debian, Mint", url: `${FILES}/SolarClient-amd64.deb` },
    ],
  };

  function detectOs() {
    const ua = navigator.userAgent, p = (navigator.userAgentData && navigator.userAgentData.platform) || navigator.platform || "";
    if (/Win/i.test(p) || /Windows/i.test(ua)) return "windows";
    if (/Mac/i.test(p) || /Mac OS X/i.test(ua)) return /iPhone|iPad/.test(ua) ? null : "macos";
    if (/Linux|X11/i.test(p) && !/Android/i.test(ua)) return "linux";
    return null;
  }

  let cache = null;
  function releases() {
    if (!cache) {
      cache = fetch(API, { cache: "no-store" })
        .then((r) => (r.ok ? r.json() : Promise.reject(r.status)))
        .then((j) => j.releases || []);
    }
    return cache;
  }

  /** Notes are "- line" text from the changelog: a list of plain lines, "Launcher:" style prefixes become tags. */
  function noteItems(notes) {
    return String(notes || "")
      .split(/\r?\n/)
      .map((l) => l.replace(/^\s*[-*]\s*/, "").trim())
      .filter(Boolean)
      .map((text) => {
        const m = text.match(/^(Launcher|Game|In game|Mod|Server|Website):\s*(.*)$/i);
        return m ? { tag: m[1], text: m[2] } : { tag: null, text };
      });
  }

  const dateText = (iso) => new Date(iso).toLocaleDateString(undefined, { day: "numeric", month: "long", year: "numeric" });

  function esc(s) {
    return String(s).replace(/[&<>"']/g, (c) => ({ "&": "&amp;", "<": "&lt;", ">": "&gt;", '"': "&quot;", "'": "&#39;" }[c]));
  }

  // small shared page bits: footer year, fade-in on scroll
  addEventListener("DOMContentLoaded", () => {
    const y = document.getElementById("year");
    if (y) y.textContent = new Date().getFullYear();
    const io = "IntersectionObserver" in window
      ? new IntersectionObserver((es) => es.forEach((e) => e.isIntersecting && (e.target.classList.add("in"), io.unobserve(e.target))), { rootMargin: "0px 0px -8% 0px" })
      : null;
    Solar.observe = (el) => (io ? io.observe(el) : el.classList.add("in"));
    document.querySelectorAll(".reveal").forEach((el) => Solar.observe(el));
  });

  return { FILES, DOWNLOADS, detectOs, releases, noteItems, dateText, esc, observe: (el) => el.classList.add("in") };
})();
