using System.Diagnostics;
using System.IO.Compression;
using System.Net;
using System.Reflection;
using System.Security.Cryptography;
using System.Text;
using System.Text.Json;
using System.Text.Json.Nodes;
using BedDefense.Core;

internal static partial class Program
{
    private static int passed;
    private static void Check(bool value, string name) { if (!value) throw new Exception("FAIL: " + name); Console.WriteLine("PASS: " + name); passed++; }
    private static void Reject(Action action, string name)
    { try { action(); } catch { Check(true, name); return; } throw new Exception("FAIL (accepted): " + name); }
    private static async Task RejectAsync(Func<Task> action, string name)
    { try { await action(); } catch { Check(true, name); return; } throw new Exception("FAIL (accepted): " + name); }
    public static async Task<int> Main(string[] args)
    {
        try
        {
            if (args.FirstOrDefault() is "--crash" or "--crash-existing")
            {
                var m = ReleaseManifest.Parse(File.ReadAllText(args[2]));
                var installation = new Installation(args[1], args[0] == "--crash-existing" ? ExistingProfiles.Resolve(args[1], args[4], args[5]) : null, m.MinecraftVersion);
                new FileTransaction(installation).Apply(m, [new(installation.Target(m.Files[0], m), args[3])], afterWrite: _ => Environment.Exit(73));
                return 2;
            }
            if (args.FirstOrDefault() == "--prepare-ui-fixture")
            {
                PrepareUiFixture(args[1], args[2]); return 0;
            }
            if (args.FirstOrDefault() == "--validate-bundle")
            {
                var m = ReleaseManifest.Parse(File.ReadAllText(Path.Combine(args[1], "manifest.json")));
                for (var i = 0; i < m.Files.Length; i++)
                    Installation.ValidatePayload(Path.Combine(args[1], "validation-cache", $"payload-{i}.bin"), m.Files[i], m);
                Check(true, "actual manifest, mod compatibility, every dependency hash and archive");
                await BundleInstall(args[1], m);
                return 0;
            }
            if (args.FirstOrDefault() == "--live-release")
            {
                using var downloads = new Downloads();
                var expected = args.Length > 1 ? ReleaseManifest.Parse(File.ReadAllText(args[1])) : null;
                var m = await new ReleaseClient(downloads).Latest(expected?.MinecraftVersion ?? ReleaseManifest.LatestMinecraft);
                if (expected is not null && m.Tag != expected.Tag) throw new IOException("Live release is not the just-published build");
                var root = Temp();
                try
                {
                    var installation = CreateMinecraft(root, minecraft: m.MinecraftVersion);
                    await new Installer(downloads, () => { }).Install(installation, m);
                    Check(installation.Healthy(m), "public GitHub Release downloaded and installed in isolated Windows fixture");
                    await new Installer(downloads, () => { }).Install(installation, m);
                    Check(installation.Healthy(m), "repeat live update is idempotent");
                    await ExistingBundle(installation, m, downloads);
                    Console.WriteLine("LIVE RELEASE: " + m.Tag);
                }
                finally { Directory.Delete(root, true); }
                return 0;
            }
            await Tests();
            await ExistingTests();
            await MultiVersionTests();
            ArtworkTests();
            Console.WriteLine($"{passed} assertions passed"); return 0;
        }
        catch (Exception e) { Console.Error.WriteLine(e); return 1; }
    }
    private static void ArtworkTests()
    {
        var root = Temp();
        try
        {
            var version = ReleaseManifest.LatestMinecraft;
            var path = Path.Combine(root, "versions", version, version + ".jar");
            Check(LauncherArtwork.ReadLocalStone(root, version) is null, "missing local texture leaves usable themed fallback");
            Directory.CreateDirectory(Path.GetDirectoryName(path)!);
            var bytes = Convert.FromBase64String(LauncherArtwork.ProfileIcon.Split(',')[1]);
            using (var zip = ZipFile.Open(path, ZipArchiveMode.Create))
            using (var file = zip.CreateEntry("assets/minecraft/textures/block/stone.png").Open()) file.Write(bytes);
            Check(LauncherArtwork.ReadLocalStone(root, version)?.SequenceEqual(bytes) == true, "texture reads only the allowed local JAR entry");
            Check(LauncherArtwork.ReadLocalStone(root, "../../outside") is null, "invalid Minecraft version rejected");
        }
        finally { Directory.Delete(root, true); }
    }
    private static string Temp() { var p = Path.Combine(Path.GetTempPath(), "beddefense-tests-" + Guid.NewGuid().ToString("N")); Directory.CreateDirectory(p); return p; }
    private static Installation CreateMinecraft(string root, bool isolatedControl = true, string minecraft = ReleaseManifest.LegacyMinecraft)
    {
        CreateVanilla(root, minecraft);
        foreach (var p in new[] { "launcher_profiles.json", "launcher_profiles_microsoft_store.json" })
            File.WriteAllText(Path.Combine(root, p), """{"profiles":{"allblocks":{"name":"AllBlocks 26.2","gameDir":"D:\\AllBlocks","lastVersionId":"fabric-26.2"}},"selectedProfile":"allblocks","settings":{"keep":true}}""");
        var i = new Installation(root, minecraft: minecraft);
        if (isolatedControl) Directory.CreateDirectory(i.Control);
        return i;
    }
    private static void CreateVanilla(string root, string minecraft)
    {
        var dir = Path.Combine(root, "versions", minecraft);
        Directory.CreateDirectory(dir);
        File.WriteAllText(Path.Combine(dir, minecraft + ".json"), JsonSerializer.Serialize(new { id = minecraft, javaVersion = new { majorVersion = 25 } }));
        File.WriteAllText(Path.Combine(dir, minecraft + ".jar"), "test fixture only; not Minecraft");
    }
    private static byte[] Jar(string id, string version, string mc = "~26.3")
    {
        using var bytes = new MemoryStream();
        using (var zip = new ZipArchive(bytes, ZipArchiveMode.Create, true))
        { var entry = zip.CreateEntry("fabric.mod.json"); entry.LastWriteTime = new DateTimeOffset(2026, 1, 1, 0, 0, 0, TimeSpan.Zero); using var writer = new StreamWriter(entry.Open()); writer.Write(JsonSerializer.Serialize(new { id, version, depends = new { minecraft = mc } })); }
        return bytes.ToArray();
    }
    private static (ReleaseManifest Manifest, Dictionary<string, byte[]> Data) Fixture(long build = 10, string minecraft = ReleaseManifest.LegacyMinecraft)
    {
        const string sha = "aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa";
        var tag = $"dev-mc{minecraft}-{build}-{sha[..12]}";
        var (loader, api) = ReleaseManifest.DependenciesFor(minecraft);
        var baseUrl = $"https://github.com/{ReleaseManifest.Repository}/releases/download/{tag}/";
        var map = new Dictionary<string, byte[]>();
        Payload P(string role, string name, string url, byte[] bytes, string? library = null)
        { map[url] = bytes; return new(role, name, url, bytes.Length, Convert.ToHexString(SHA256.HashData(bytes)).ToLowerInvariant(), library); }
        var lib = $"net/fabricmc/fabric-loader/{loader}/fabric-loader-{loader}.jar";
        var profile = JsonSerializer.SerializeToUtf8Bytes(new {
            id = $"beddefense-fabric-{loader}-{minecraft}", inheritsFrom = minecraft,
            mainClass = "net.fabricmc.loader.impl.launch.knot.KnotClient",
            libraries = new[] { new { name = "net.fabricmc:fabric-loader:" + loader, url = "https://maven.fabricmc.net/" } }
        });
        var version = $"0.1.0-alpha.{build}+{minecraft}";
        var predicate = minecraft == ReleaseManifest.LegacyMinecraft ? "~26.3" : minecraft;
        var files = new[] {
            P("beddefense", "beddefense-test.jar", baseUrl + "beddefense-test.jar", Jar("beddefense", version, predicate)),
            P("fabricApi", $"fabric-api-{api}.jar", $"https://maven.fabricmc.net/net/fabricmc/fabric-api/fabric-api/{api}/fabric-api-{api}.jar", Jar("fabric-api", api, predicate)),
            P("fabricProfile", "fabric-profile.json", baseUrl + "fabric-profile.json", profile),
            P("library", $"fabric-loader-{loader}.jar", "https://maven.fabricmc.net/" + lib, Jar("fixture-library", loader), lib)
        };
        return (new(1, "dev", minecraft, loader, api, version, sha, build, tag, "test notes", files), map);
    }
    private sealed class FakeHttp(Dictionary<string, byte[]> data) : HttpMessageHandler
    {
        public int Requests;
        protected override Task<HttpResponseMessage> SendAsync(HttpRequestMessage request, CancellationToken ct)
        {
            Requests++;
            var key = Uri.UnescapeDataString(request.RequestUri!.AbsoluteUri);
            return Task.FromResult(data.TryGetValue(key, out var value)
                ? new HttpResponseMessage(HttpStatusCode.OK) { Content = new ByteArrayContent(value) }
                : new HttpResponseMessage(HttpStatusCode.NotFound));
        }
    }
    private static async Task BundleInstall(string path, ReleaseManifest m)
    {
        var data = m.Files.Select((f, i) => (f.Url, Bytes: File.ReadAllBytes(Path.Combine(path, "validation-cache", $"payload-{i}.bin")))).ToDictionary(x => x.Url, x => x.Bytes);
        using var downloads = new Downloads(new FakeHttp(data));
        var root = Temp();
        try
        {
            var i = CreateMinecraft(root, minecraft: m.MinecraftVersion);
            await new Installer(downloads, () => { }).Install(i, m);
            Check(i.Healthy(m), "actual release bundle end-to-end fixture install");
            await ExistingBundle(i, m, downloads);
        }
        finally { Directory.Delete(root, true); }
    }
    private static async Task Tests()
    {
        var (m, data) = Fixture();
        Check(ReleaseManifest.Parse(JsonSerializer.Serialize(m, ReleaseManifest.Json)).Tag == m.Tag, "manifest parsing");
        Reject(() => (m with { MinecraftVersion = "26.2" }).Validate(), "reject unsupported Minecraft");
        Reject(() => (m with { LoaderVersion = "0.18.0" }).Validate(), "reject dependency mismatch");
        Reject(() => (m with { SchemaVersion = 2 }).Validate(), "reject unknown schema");
        Reject(() => (m with { Files = [.. m.Files, m.Files[0]] }).Validate(), "reject duplicate targets");
        Reject(() => (m with { Files = m.Files.Select((f, i) => i == 0 ? f with { Url = f.Url.Replace("darkkyoung", "attacker") } : f).ToArray() }).Validate(), "reject different release owner");
        foreach (var path in new[] { "../x", "C:/Windows/a", "foo\\bar", "foo/../bar", "con.jar", "x:y", "/tmp/a", "foo./x" }) Reject(() => SafePaths.Relative(path), "reject path " + path);
        foreach (var url in new[] { "http://github.com/a", "https://github.com.evil.test/a", "https://user:pass@github.com/a", "https://127.0.0.1/a", "file:///tmp/a" }) Reject(() => NetworkPolicy.Validate(url), "reject URL " + url);
        var root = Temp();
        try
        {
            var noMinecraft = new Installation(root);
            Reject(noMinecraft.ValidateExistingMinecraft, "no launcher does not fabricate game data");
            Check(!Directory.Exists(noMinecraft.Instance), "missing game left untouched");
            var installation = CreateMinecraft(root, minecraft: m.MinecraftVersion); installation.ValidateExistingMinecraft();
            var allblocks = Path.Combine(root, "instances", "AllBlocks_26.2", "saves"); Directory.CreateDirectory(allblocks);
            var marker = Path.Combine(allblocks, "level.dat"); File.WriteAllText(marker, "untouched");
            var originalProfile = File.ReadAllText(installation.ProfilePaths()[0]);
            using (var held = new InstallLock(installation)) Reject(() => { using var other = new InstallLock(installation); }, "exclusive duplicate install lock");
            var handler = new FakeHttp(data);
            using var downloads = new Downloads(handler);
            var installer = new Installer(downloads, () => { });
            await RejectAsync(() => new Installer(downloads, () => throw new IOException("game running")).Install(installation, m), "running game blocks before download");
            Check(handler.Requests == 0, "blocked install performed no network work");
            var reported = new List<InstallProgress>();
            await installer.Install(installation, m, new InlineProgress<InstallProgress>(reported.Add));
            Check(reported.Any(p => p.DownloadPercent == 100) && reported.Where(p => p.DownloadPercent is not null).All(p => p.DownloadPercent is >= 0 and <= 100 && p.Stage.StartsWith("다운로드:")), "byte progress is explicit and bounded on download stages only");
            Check(reported.Any(p => p.Stage.Contains("무결성") && p.DownloadPercent is null), "verification never reports a synthetic download percentage");
            Check(installation.Healthy(m), "first install and post-install hashes");
            Check(File.ReadAllText(marker) == "untouched", "AllBlocks directory preserved");
            foreach (var path in installation.ProfilePaths())
            {
                var json = JsonNode.Parse(File.ReadAllText(path))!;
                Check(JsonNode.DeepEquals(json["profiles"]?["allblocks"], JsonNode.Parse(originalProfile)?["profiles"]?["allblocks"]), "other launcher profile preserved: " + Path.GetFileName(path));
                Check(json["selectedProfile"]?.GetValue<string>() == "allblocks" && json["settings"]?["keep"]?.GetValue<bool>() == true, "launcher preferences preserved");
                Check(json["profiles"]?[installation.ProfileKey]?["gameDir"]?.GetValue<string>() == installation.Instance, "isolated gameDir registered");
                var icon = json["profiles"]?[installation.ProfileKey]?["icon"]?.GetValue<string>() ?? "";
                const string pngPrefix = "data:image/png;base64,";
                Check(icon.StartsWith(pngPrefix, StringComparison.Ordinal)
                    && Convert.FromBase64String(icon[pngPrefix.Length..]).AsSpan(0, 8)
                        .SequenceEqual(new byte[] {137, 80, 78, 71, 13, 10, 26, 10}),
                    "managed official launcher profile embeds a PNG icon: " + Path.GetFileName(path));
            }
            var calls = handler.Requests;
            var managedProfilePath = installation.ProfilePaths()[0];
            var legacy = JsonNode.Parse(File.ReadAllText(managedProfilePath))!;
            legacy["profiles"]![installation.ProfileKey]!["icon"] = "Red_Bed";
            File.WriteAllText(managedProfilePath, legacy.ToJsonString());
            Check(!installation.Healthy(m), "old managed icon prompts an in-place profile repair");
            await installer.Install(installation, m);
            Check(handler.Requests == calls && installation.Healthy(m), "same version avoids duplicate download");
            var target = installation.Target(m.Files[0], m);
            Downloads.Verify(target, m.Files[0].Size, m.Files[0].Sha256); Check(true, "SHA-256 succeeds");
            Reject(() => Downloads.Verify(target, m.Files[0].Size, new string('0', 64)), "SHA-256 mismatch rejected");
            Reject(() => Downloads.Verify(target, m.Files[0].Size + 1, m.Files[0].Sha256), "size mismatch rejected");
            var unrelated = Path.Combine(installation.Instance, "mods", "another-mod.jar"); File.WriteAllBytes(unrelated, Jar("other-author", "1.0"));
            var world = Path.Combine(installation.Instance, "saves", "world.dat"); File.WriteAllText(world, "world");
            var config = Path.Combine(installation.Instance, "config", "custom.json"); File.WriteAllText(config, "config");
            var (newer, newData) = Fixture(11);
            using var downloads2 = new Downloads(new FakeHttp(newData));
            await new Installer(downloads2, () => { }).Install(installation, newer);
            Check(installation.Healthy(newer) && installation.Installed()?.BuildNumber == 11, "new build selected and applied");
            Check(Directory.GetFiles(Path.GetDirectoryName(target)!, "beddefense*.jar").Length == 1, "one managed Bed Defense JAR");
            Check(File.Exists(unrelated) && File.ReadAllText(world) == "world" && File.ReadAllText(config) == "config", "other authors, saves and config preserved");
            await RejectAsync(() => installer.Install(installation, m), "downgrade blocked");
            var before = Downloads.Hash(target);
            var source = Path.Combine(root, "replacement.tmp"); File.WriteAllBytes(source, data[m.Files[0].Url]);
            Reject(() => new FileTransaction(installation).Apply(newer, [new(target, source)], afterWrite: _ => throw new IOException("injected failure")), "replacement failure reports rollback");
            Check(Downloads.Hash(target) == before, "rollback restored previous bytes");
            Check(!File.Exists(Path.Combine(installation.Control, "transaction.json")), "rollback journal cleared");
            var apiTarget = installation.Target(newer.Files[1], newer);
            var apiBefore = Downloads.Hash(apiTarget);
            var profileTarget = installation.ProfilePaths()[0];
            var profileBefore = Downloads.Hash(profileTarget);
            Reject(() => new FileTransaction(installation).Apply(newer, [new(target, source), new(apiTarget, source), new(profileTarget, source)], afterWrite: n => { if (n == 2) throw new IOException("failure after profile update"); }), "multi-file apply fails after profile write");
            Check(Downloads.Hash(target) == before && Downloads.Hash(apiTarget) == apiBefore && Downloads.Hash(profileTarget) == profileBefore, "whole transaction restores mod, API and launcher profile");
            Reject(() => new FileTransaction(installation).Apply(newer, [new(target, source, RequireAbsent: true)]), "create-only target refuses an existing file");
            Check(Downloads.Hash(target) == before, "create-only collision preserves bytes");
            Reject(() => new FileTransaction(installation).Apply(newer, [new(profileTarget, source, new string('0', 64))]), "concurrent profile edit detected before swap");
            Check(Downloads.Hash(profileTarget) == profileBefore, "concurrent profile conflict preserves profile");

            var conflict = Path.Combine(installation.Instance, "mods", "manually-installed.jar"); File.WriteAllBytes(conflict, Jar("beddefense", "9.0"));
            await RejectAsync(() => new Installer(downloads2, () => { }).Install(installation, newer), "duplicate mod id blocked without deletion");
            Check(File.Exists(conflict), "manual conflicting JAR preserved"); File.Delete(conflict);
            var (bad, badData) = Fixture(12); badData[bad.Files[0].Url] = [1, 2, 3];
            using var broken = new Downloads(new FakeHttp(badData));
            await RejectAsync(() => new Installer(broken, () => { }).Install(installation, bad), "corrupt download fails before swap");
            Check(Downloads.Hash(target) == before && installation.Installed()?.BuildNumber == 11, "download failure preserves install state and old mod");
            using var offline = new Downloads(new FakeHttp([]));
            await RejectAsync(() => new Installer(offline, () => { }).Install(installation, bad), "network failure retains installation");
            Check(Downloads.Hash(target) == before, "network failure preserves old JAR");
            // Real process termination, not a caught exception, exercises durable recovery.
            var manifestPath = Path.Combine(root, "crash-manifest.json"); File.WriteAllText(manifestPath, JsonSerializer.Serialize(newer, ReleaseManifest.Json));
            var start = new ProcessStartInfo(Environment.ProcessPath!) { UseShellExecute = false };
            if (Path.GetFileNameWithoutExtension(Environment.ProcessPath!).Equals("dotnet", StringComparison.OrdinalIgnoreCase)) start.ArgumentList.Add(Assembly.GetExecutingAssembly().Location);
            foreach (var a in new[] { "--crash", root, manifestPath, source }) start.ArgumentList.Add(a);
            using (var child = Process.Start(start)!) { await child.WaitForExitAsync(); Check(child.ExitCode == 73, "process actually terminated during swap"); }
            Check(Downloads.Hash(target) != before, "crash left uncommitted new bytes");
            Check(new FileTransaction(installation).Recover(), "startup recovers interrupted transaction");
            Check(Downloads.Hash(target) == before, "crash recovery restored previous version");
            Reject(() => new FileTransaction(installation).Apply(newer, [new(marker, source)]), "journal cannot target AllBlocks");
            // GitHub list: newest stable, wrong MC, drafts and incomplete uploads are excluded.
            object Release(string tag, bool draft = false, bool prerelease = true, bool asset = true) => new { tag_name = tag, draft, prerelease, assets = asset ? new[] { new { name = "manifest.json", state = "uploaded", browser_download_url = $"https://github.com/{ReleaseManifest.Repository}/releases/download/{tag}/manifest.json" } } : [] };
            var releaseData = new Dictionary<string, byte[]> {
                [$"https://api.github.com/repos/{ReleaseManifest.Repository}/releases?per_page=100&page=1"] = JsonSerializer.SerializeToUtf8Bytes(new[] { Release(bad.Tag, draft:true), Release(m.Tag), Release(newer.Tag), Release("dev-mc26.2-900-aaaaaaaaaaaa"), Release("stable-mc26.3-999-aaaaaaaaaaaa", prerelease:false), Release("dev-mc26.3-999-aaaaaaaaaaaa", asset:false) }),
                [$"https://github.com/{ReleaseManifest.Repository}/releases/download/{newer.Tag}/manifest.json"] = JsonSerializer.SerializeToUtf8Bytes(newer, ReleaseManifest.Json)
            };
            using var listing = new Downloads(new FakeHttp(releaseData));
            Check((await new ReleaseClient(listing).Latest()).BuildNumber == 11, "select highest complete compatible dev release");
            if (OperatingSystem.IsWindows())
            {
                var outside = Temp();
                var link = Path.Combine(root, "junction");
                try
                {
                    var junction = new ProcessStartInfo("cmd.exe") { UseShellExecute = false, RedirectStandardOutput = true };
                    foreach (var a in new[] { "/c", "mklink", "/J", link, outside }) junction.ArgumentList.Add(a);
                    using var process = Process.Start(junction)!;
                    await process.WaitForExitAsync();
                    Check(process.ExitCode == 0, "Windows junction test fixture created");
                    Reject(() => SafePaths.Under(root, "junction/file.jar"), "Windows junction escape rejected");
                }
                finally { if (Directory.Exists(link)) Directory.Delete(link); Directory.Delete(outside, true); }
            }
            else
            {
                var outside = Temp();
                try { var link = Path.Combine(root, "linked"); Directory.CreateSymbolicLink(link, outside); Reject(() => SafePaths.Under(root, "linked/file.jar"), "symlink escape rejected"); Directory.Delete(link);
                    Directory.CreateSymbolicLink(link, Path.Combine(outside, "missing")); Reject(() => SafePaths.Under(root, "linked/file.jar"), "dangling symlink escape rejected"); File.Delete(link); }
                finally { Directory.Delete(outside, true); }
            }
        }
        finally { Directory.Delete(root, true); }
    }
}
