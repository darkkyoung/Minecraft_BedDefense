# Minecraft 26.4 — Deep Freeze raid diversity (Alpha.15 candidate)

New run only: Easy profile 5, Normal profile 6, Hard profile 7. Existing profile 0–4 roster rules and 26.3 branch are unchanged. No nightly total, captain, siege, bed, lifecycle, save folder or launcher change. Normal and Hard keep the existing single persisted draw per raid; all replacements deterministic from profile/effective day/draw. Each regular source kind retains at least one slot if present. Final captain is never replaced.

| Added regular role | Easy | Normal | Hard |
| --- | --- | --- | --- |
| Frostbite | 25 | 15 | 5 |
| Bogged | 30 | 20 | 10 |
| Parched | 50 | 30 | 15 |
| Breeze | 60 | 40 | 25 |
| Baby Frostbite | 80 | 60 | 30 |

Easy also fills missing regular types (husk 3, drowned 12, cave spider 20, stray 30, spider 35, skeleton 45, creeper 50, designated baby zombie 55, pillager 60) with small shares. These are unlock days, not guarantees if insufficient replacement slots. Counts use floor of regular total times configured percentage with a minimum target of one; existing specimens count toward target. Designated baby slots never get extra Speed. Hard profile 7 matches Normal/Easy Speed III from roster day 51 for previously eligible ground roles plus Frostbite/Bogged/Parched. Native vanilla behaviors/gear retained for new roles. No custom forced mounted AI, biome modifier or Sulfur Cube yet.

Conversion: Fabric callback transfers the previous raid ledger record to the converted UUID before old entity discard. Existing water guards stay. Natural non-raiders are untouched. The unit test verifies ledger transfer; actual powder-snow/water conversion, equipment drops and combat AI require server acceptance, including new entity spawn and ledger lifecycle, not just compiling. No claim of physical gameplay acceptance. Public release requires green server/client/Windows gates, and a manual check of the real release updater.

Test new worlds at days 1, 10, 25, 50, 80, 100; replay old in-progress profiles; inspect natural and raid zombie/Frostbite powder-snow and water conversion; check Breeze attack/bed navigation, baby variants, late Speed III, HUD, multiplayer and dawn accounting.

Additional server GameTests create all four new entity types, verify actual baby Frostbite and Speed III effects, and exercise ledger handoff between real server entities. This does not simulate the complete natural conversion timer; that remains required for release acceptance.
