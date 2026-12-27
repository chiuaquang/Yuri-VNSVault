#!/usr/bin/env python3
"""Generate self-hosted README badges from the public GitHub repository metrics."""
import html
import json
import os
from pathlib import Path
from urllib.request import Request, urlopen

ROOT = Path(__file__).resolve().parent.parent
REPO = "chiuaquang/Yuri-VNSVault"
API = f"https://api.github.com/repos/{REPO}"

def get(path):
    headers = {"Accept": "application/vnd.github+json", "User-Agent": "Yuri-VNSVault-README",
               "X-GitHub-Api-Version": "2022-11-28"}
    token = os.getenv("GITHUB_TOKEN")
    if token:
        headers["Authorization"] = "Bearer " + token
    with urlopen(Request(API + path, headers=headers), timeout=25) as response:
        return json.load(response)

def all_downloads():
    total = 0
    page = 1
    while True:
        releases = get(f"/releases?per_page=100&page={page}")
        if not isinstance(releases, list):
            raise ValueError("Unexpected releases response")
        for release in releases:
            if release.get("draft"):
                continue
            # Release assets are separately paginated so the total is not
            # capped by embedded asset listings or a recent-release window.
            assets = release.get("assets")
            if not isinstance(assets, list):
                raise ValueError("Missing release asset listing")
            if len(assets) >= 100:
                asset_page = 1
                while True:
                    rows = get(f"/releases/{int(release['id'])}/assets?per_page=100&page={asset_page}")
                    total += sum(int(a["download_count"]) for a in rows)
                    if len(rows) < 100:
                        break
                    asset_page += 1
            else:
                total += sum(int(a["download_count"]) for a in assets)
        if len(releases) < 100:
            return total
        page += 1

def badge(name, value, color):
    label, value = str(name), str(value)
    # badges use small ASCII labels, version tags and integer counters
    def width(s):
        return int(sum(3.4 if c in "1il. " else 8.5 if c in "MW" else 6.5 for c in s) + 15)
    left, right = width(label), width(value)
    w = left + right
    title = html.escape(f"{label}: {value}", quote=True)
    label, value = html.escape(label), html.escape(value)
    return (
        f'<svg xmlns="http://www.w3.org/2000/svg" width="{w}" height="20" role="img" aria-label="{title}">\n'
        f'  <title>{title}</title>\n'
        f'  <rect width="{left}" height="20" fill="#25324a"/>\n'
        f'  <rect x="{left}" width="{right}" height="20" fill="#{color}"/>\n'
        f'  <g font-family="Verdana, Geneva, sans-serif" font-size="11" text-anchor="middle">\n'
        f'    <text x="{left/2:.1f}" y="14" fill="#fff">{label}</text>\n'
        f'    <text x="{left+right/2:.1f}" y="14" fill="#172238">{value}</text>\n'
        '  </g>\n</svg>\n'
    )

def main():
    repo = get("")
    release = get("/releases/latest")
    version = release["tag_name"]
    stars = int(repo["stargazers_count"])
    downloads = all_downloads()
    if stars < 0 or downloads < 0 or not version:
        raise ValueError("Unexpected metrics")
    # Finish all API requests before changing the previous good snapshot.
    data = {"release": badge("Release", version, "91bee9"),
            "stars": badge("Stars", stars, "f0d49b"),
            "downloads": badge("Downloads", downloads, "91bee9")}
    target = ROOT / "docs/badges"
    target.mkdir(parents=True, exist_ok=True)
    for name, svg in data.items():
        file = target / (name + ".svg")
        if not file.exists() or file.read_text(encoding="utf-8") != svg:
            file.write_text(svg, encoding="utf-8")
    print(f"Release {version}, {stars} stars, {downloads} public release asset downloads")

if __name__ == "__main__":
    main()
