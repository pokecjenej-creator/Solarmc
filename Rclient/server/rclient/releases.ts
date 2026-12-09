// Release helpers shared by publishing (stable download names) and the website's public release list.

/** The .deb and .dmg files of a version and their stable names (SolarClient-amd64.deb, SolarClient-aarch64.dmg...). */
export function stableDownloads(version: string, platforms: string[]): [string, string][] {
  const out: [string, string][] = [];
  if (platforms.includes("linux-x86_64")) out.push([`SolarClient-${version}-amd64.deb`, "SolarClient-amd64.deb"]);
  for (const arch of ["aarch64", "x86_64"]) {
    if (platforms.includes(`macos-${arch}`) || platforms.includes(`darwin-${arch}`)) {
      out.push([`SolarClient-${version}-${arch}.dmg`, `SolarClient-${arch}.dmg`]);
    }
  }
  return out;
}

export function releaseView(r: { version: string; notes: string; date: Date | string; banner: string | null; platforms: Record<string, unknown> }) {
  const keys = Object.keys(r.platforms ?? {});
  return {
    version: r.version,
    notes: r.notes,
    date: new Date(r.date).toISOString(),
    banner: r.banner,
    windows: keys.includes("windows-x86_64"),
    linux: keys.includes("linux-x86_64"),
    macos: keys.some((k) => k.startsWith("macos-") || k.startsWith("darwin-")),
  };
}
