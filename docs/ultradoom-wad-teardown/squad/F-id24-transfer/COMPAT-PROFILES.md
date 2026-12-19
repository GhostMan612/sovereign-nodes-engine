# Compat profiles — VANILLA_STRICT vs SOVEREIGN_EXTENDED

Decision frame: **feature level ≠ playsim strictness.** GAMECONF declares
`executable=id24, mode=retail` in both profiles because UMAPINFO, SBARDEF,
SKYDEFS, DEMOLOOP and GAMECONF itself state a limit-removing minimum.
VANILLA_STRICT is an engine playsim profile running on ID24 data;
SOVEREIGN_EXTENDED is the campaign profile. One data set, two rule sets —
no forked WADs, bake selects profile defaults, player selects at menu.

| Dimension | VANILLA_STRICT (Classic) | SOVEREIGN_EXTENDED (campaign) |
|---|---|---|
| UMAPINFO | `UMAPINFO.strict.txt` semantics: episode select, ExM8 finale defaults, secret rejoin | `UMAPINFO.extended.txt`: continuous E1→E4, original chapter/secret cards, E4M8 endgame |
| Playsim | doom1.9 behaviour incl. bugs that demos depend on; comp options profile-owned | Bug-fixed/limit-removing playsim; ID24 mapping additions live in seam geometry only |
| Director | **Off.** Authored placement only; replay hash must match director-free baseline | **Kept, on.** Era pools (E1–E4 = Doom-I roster), anchors in seam/annex data, never LOS/<192u/seam/key tiles |
| Carry / toll | Pistol-start per episode (vanilla) | Full carry inside Operation; toll between Operations (heavy ammo ~⅓, health/armor reset) |
| Death | Vanilla restart of map | Operation restart + corpse-drop, keys never drop |
| Seams | Intermission screens only; no stitching | Physical candidates (E1 non-secret 81–87 re-scored) or virtual seam chambers; secret/chapter always virtual |
| ID24 things | None spawn; 36864–36917 inert | Director/connective vocabulary only, chapter-gated; none placed in transferred maps |
| ID24 specials | Inert (no seam geometry loaded) | 2048–2056/2075–2098 in original seam geometry; 2069–2074 banned in Operation flow |
| Display | Retro/Classic presentation | HD/FHD widescreen default; SBARDEF overlay bar available |
| Music | Map lump as authored (E4→D_E1M* reuse explicit) | Dynamic deck allowed; −1.5 dBTP ceiling; cosmetic/replay-safe |
| Demos | DEMO1–DEMO4 play under strict playsim, director off — desync = blocker | Attract loop forces strict playsim for demo entries regardless of campaign profile |
| Saves/replay | Hash-stable vs vanilla baseline | Hash-stable within profile+seed; profile recorded in save/replay header |

## Rules that bind both

- No BYO/import/SAF; straight to menu; DEMOLOOP is idle attract only.
- Jumping/crouching/freeaim disallowed in UMAPINFO both profiles — movement
  is vanilla; extended profile changes presentation and connective tissue,
  not traversal physics inside transferred maps.
- `options` in GAMECONF stays null: comp_* values are profile-owned engine
  data. Baking them into GAMECONF would freeze one profile into the data
  and fight the other. If a future bake needs OPTIONS, it ships per-profile.
- Profile is recorded in every save/replay; loading a strict save under
  extended (or vice versa) is a refused state, not a silent conversion.
- Power Fantasy director on/off remains a Glenn call (sources conflict);
  implement as profile flag, default follows his ruling.
