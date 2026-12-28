import { readFileSync } from "node:fs";

const marker = "audit-coordinate:";
const coordinates = new Set(
    readFileSync(0, "utf8").split(/\r?\n/)
        .filter((line) => line.startsWith(marker))
        .map((line) => line.slice(marker.length)),
);
if (coordinates.size === 0) throw new Error("Gradle supplied no resolved Maven coordinates");

const queries = Array.from(coordinates, (coordinate) => {
    const [group, artifact, version, ...extra] = coordinate.split(":");
    if (!group || !artifact || !version || extra.length) throw new Error("Invalid Maven coordinate");
    return { package: { ecosystem: "Maven", name: group + ":" + artifact }, version };
});

const response = await fetch("https://api.osv.dev/v1/querybatch", {
    method: "POST",
    headers: { "content-type": "application/json" },
    body: JSON.stringify({ queries }),
    signal: AbortSignal.timeout(30_000),
});
if (!response.ok) throw new Error("OSV returned HTTP " + response.status);
const { results } = await response.json();
if (!Array.isArray(results) || results.length !== queries.length) {
    throw new Error("OSV returned an incomplete audit");
}

let matches = 0;
for (const [index, result] of results.entries()) {
    const query = queries[index];
    for (const advisory of result.vulns ?? []) {
        console.error(query.package.name + ":" + query.version + " " + advisory.id);
        matches++;
    }
}
console.log("OSV checked " + queries.length + " Maven coordinates; " + matches + " advisory matches.");
if (matches > 0) process.exitCode = 1;
