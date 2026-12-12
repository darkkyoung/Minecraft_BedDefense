import unittest
from watch_minecraft import REQUIRED_ASSETS, choose_api, choose_loader, select_release


class WatchMinecraftTests(unittest.TestCase):
    def setUp(self):
        self.manifest = {"latest": {"release": "26.4", "snapshot": "26.4.1-rc-1"}, "versions": [
            {"id": "26.4.1-rc-1", "type": "snapshot", "releaseTime": "2026-12-10"},
            {"id": "26.4", "type": "release", "releaseTime": "2026-12-08"},
            {"id": "26.3", "type": "release", "releaseTime": "2026-09-15"}]}

    def release(self, version, build=10, draft=False, complete=True):
        return {"tag_name": f"dev-mc{version}-{build}-{'a' * 12}", "draft": draft, "prerelease": True,
                "assets": [{"name": name, "state": "uploaded"} for name in
                           (REQUIRED_ASSETS | {"beddefense-test.jar"} if complete else {"manifest.json"})]}

    def test_ignores_snapshots_drafts_and_incomplete_releases(self):
        old = self.release("26.3")
        self.assertEqual(select_release(self.manifest, [self.release("26.4.1-rc-1"), self.release("26.4", draft=True),
                         self.release("26.4", complete=False), old]), ("26.4", "probe", old["tag_name"]))

    def test_supported_and_newest_baseline(self):
        old, new = self.release("26.3", build=999), self.release("26.4", build=11)
        self.assertEqual(select_release(self.manifest, [old, new]), ("26.4", "supported", None))
        self.manifest["latest"]["release"] = "26.5"
        self.manifest["versions"].append({"id": "26.5", "type": "release", "releaseTime": "2026-12-15"})
        self.assertEqual(select_release(self.manifest, [old, new]), ("26.5", "probe", new["tag_name"]))

    def test_fabric_selects_matching_stable_dependencies(self):
        names = ("0.100.0+26.3", "0.169.9+26.4", "0.169.10+26.4", "0.170.0-beta+26.4")
        xml = "<metadata><versioning><versions>" + "".join(f"<version>{n}</version>" for n in names) + "</versions></versioning></metadata>"
        self.assertEqual(choose_api(xml, "26.4"), "0.169.10+26.4")
        self.assertEqual(choose_api(xml, "26.4.1"), "0.169.10+26.4")
        self.assertEqual(choose_api(xml.replace("</versions>", "<version>0.170.0+26.4.1</version></versions>"), "26.4.1"), "0.170.0+26.4.1")
        self.assertIsNone(choose_api(xml, "26.5"))
        self.assertEqual(choose_loader([{"loader": {"version": "0.21.0", "stable": False}},
                                        {"loader": {"version": "0.20.1", "stable": True}}]), "0.20.1")


if __name__ == "__main__":
    unittest.main()
