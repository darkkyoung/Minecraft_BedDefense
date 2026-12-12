using System.Text.Json;
using BedDefense.Core;

internal static partial class Program
{
    private static async Task MultiVersionTests()
    {
        const string oldVersion = ReleaseManifest.LegacyMinecraft, newVersion = ReleaseManifest.LatestMinecraft;
        // The old Minecraft version can have a much higher build counter. Never
        // rank releases by build number without first filtering by Minecraft version.
        var (old, oldData) = Fixture(999, oldVersion);
        var (next, nextData) = Fixture(2, newVersion);
        foreach (var (url, content) in nextData) oldData.Add(url, content);
        object Candidate(ReleaseManifest m) => new
        {
            draft = false, prerelease = true, tag_name = m.Tag,
            assets = new[] { new { name = "manifest.json", state = "uploaded", browser_download_url = ManifestUrl(m) } }
        };
        oldData[$"https://api.github.com/repos/{ReleaseManifest.Repository}/releases?per_page=100&page=1"] =
            JsonSerializer.SerializeToUtf8Bytes(new[] { Candidate(old), Candidate(next) });
        foreach (var m in new[] { old, next })
            oldData[ManifestUrl(m)] = JsonSerializer.SerializeToUtf8Bytes(m, ReleaseManifest.Json);
        using var downloads = new Downloads(new FakeHttp(oldData));
        var client = new ReleaseClient(downloads);
        Check((await client.Latest(newVersion)).Tag == next.Tag && (await client.Latest(oldVersion)).Tag == old.Tag,
            "release catalog selects within the selected Minecraft version");
        await RejectAsync(() => client.Latest("26.4.1-rc-1"), "prerelease cannot be selected");

        var root = Temp();
        try
        {
            var existingOld = CreateMinecraft(root, minecraft: oldVersion);
            CreateVanilla(root, newVersion);
            var isolatedNew = new Installation(root, minecraft: newVersion);
            var installer = new Installer(downloads, () => { });
            await installer.Install(existingOld, old);
            var oldWorld = Path.Combine(existingOld.Instance, "saves", "keep.txt");
            File.WriteAllText(oldWorld, "preserve");
            var oldHashes = Snapshot(Directory.EnumerateFiles(existingOld.Instance, "*", SearchOption.AllDirectories));
            Check(existingOld.ProfileKey != isolatedNew.ProfileKey && existingOld.Instance != isolatedNew.Instance,
                "independent profile and game directory are keyed by Minecraft version");
            await RejectAsync(() => installer.Install(existingOld, next), "wrong release rejected before changing older instance");
            await installer.Install(isolatedNew, next);
            Check(existingOld.Healthy(old) && isolatedNew.Healthy(next) && Same(oldHashes),
                "26.4 independent install leaves the 26.3 profile, mod, and world intact");

            var game = Path.Combine(root, "new-fabric");
            Directory.CreateDirectory(Path.Combine(game, "mods"));
            var api = next.Files.Single(f => f.Role == "fabricApi");
            File.WriteAllBytes(Path.Combine(game, "mods", "fabric-api-user.jar"), nextData[api.Url]);
            var p = AddProfile(root, game, "latest-fabric", next.LoaderVersion, minecraft: newVersion);
            var selected = new Installation(root, p);
            Check(selected.MinecraftVersion == newVersion, "Fabric game version is derived from inherited Minecraft metadata");
            await installer.Install(selected, await client.Latest(selected.MinecraftVersion));
            Check(selected.Healthy(next), "existing 26.4 Fabric profile installs only its compatible mod");

            _ = AddProfile(root, game, "shared-old-fabric", old.LoaderVersion, minecraft: oldVersion);
            var preserved = Snapshot(Directory.EnumerateFiles(game, "*", SearchOption.AllDirectories));
            await RejectAsync(() => installer.Install(selected, next), "different game versions sharing a mods directory block installation");
            Check(Same(preserved), "shared-folder refusal preserves every installed file");
        }
        finally { Directory.Delete(root, true); }
    }

    private static string ManifestUrl(ReleaseManifest m) =>
        $"https://github.com/{ReleaseManifest.Repository}/releases/download/{m.Tag}/manifest.json";
}
