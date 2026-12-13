using System.IO.Compression;

namespace BedDefense.Core;

public static class LauncherArtwork
{
    private const string Stone = "assets/minecraft/textures/block/stone.png";
    private static readonly byte[] PngHeader = [137, 80, 78, 71, 13, 10, 26, 10];
    public static string ProfileIcon { get; } = LoadProfileIcon();

    private static string LoadProfileIcon()
    {
        using var resource = typeof(LauncherArtwork).Assembly.GetManifestResourceStream("BedDefense.ProfileIcon.png")
            ?? throw new InvalidOperationException("Bed Defense profile icon is not embedded.");
        using var png = new MemoryStream();
        resource.CopyTo(png);
        return "data:image/png;base64," + Convert.ToBase64String(png.ToArray());
    }

    // Vanilla art is read only from a user's existing official, version-specific client JAR.
    // Nothing is extracted to disk, fetched, or included in the installer.
    public static byte[]? ReadLocalStone(string root, string minecraft)
    {
        if (!ReleaseManifest.SupportedGames.Contains(minecraft, StringComparer.Ordinal)) return null;
        try
        {
            var jar = SafePaths.Under(root, $"versions/{minecraft}/{minecraft}.jar");
            if (!File.Exists(jar)) return null;
            SafePaths.NoLinks(jar);
            using var zip = ZipFile.OpenRead(jar);
            var entry = zip.GetEntry(Stone);
            if (entry is null || entry.Length is < 24 or > 65536) return null;
            using var stream = entry.Open();
            var bytes = new byte[(int)entry.Length];
            stream.ReadExactly(bytes);
            if (!bytes.AsSpan(0, 8).SequenceEqual(PngHeader)) return null;
            var size = bytes.AsSpan(16, 8);
            // Only small square textures; reject oversized decoder allocations entirely.
            int width = System.Buffers.Binary.BinaryPrimitives.ReadInt32BigEndian(size);
            int height = System.Buffers.Binary.BinaryPrimitives.ReadInt32BigEndian(size[4..]);
            return width == height && width is >= 8 and <= 128 ? bytes : null;
        }
        catch (Exception error) when (error is IOException or UnauthorizedAccessException or ArgumentException or InvalidDataException)
        {
            return null;
        }
    }
}
