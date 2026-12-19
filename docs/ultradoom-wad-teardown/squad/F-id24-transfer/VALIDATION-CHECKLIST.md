# Validation checklist — laptop bake (fail-closed)

Run on Glenn's laptop/private bake path. Any FAIL stops the bake; no
partial package ships. Record results with hashes; WADs never travel.

## Source identity
- [ ] V-01 DOOM.WAD = 12,408,292 B, MD5 `c4fe9fd920207691a9f493668e0a2083`,
      SHA-256 `6fdf361847b46228cfebd9f3af09cd844282ac75f3edbb61ca4cb27103ce2e7f`
      (Ultimate v1.9ud, per op1/bake-manifest-doom.json).
- [ ] V-02 Lump directory = 2,306 lumps, 36 maps E1M1–E4M9, census totals
      reproduce (5,616 sectors / 32,114 linedefs / 165 secrets).

## Draft lumps
- [ ] V-03 Each JSON draft parses strict ISO JSON; root has exactly
      type/version/metadata/data; metadata has author/timestamp/application;
      type+version match spec (gameconf/status bar `statusbar`/skydefs/
      demoloop, all 1.0.0). No comments, no trailing commas.
- [ ] V-04 SKY1–SKY4 confirmed as TEXTURE1/2 entries (directory patch names
      alone do not prove it); F_SKY1 flat present; SKYDEFS flatmapping null
      so per-episode default sky resolution still works.
- [ ] V-05 SBARDEF number-font stem `STTNUM` resolves STTNUM0–9 and the
      minus/percent glyphs in the reference implementation; if stem rules
      differ, fix draft — do not ship a bar with missing glyphs. Classic
      bar coordinates compared against reference bar; slots 8/9 absent is
      intentional for E1–E4.
- [ ] V-06 Exactly ONE UMAPINFO variant in the package (extended or strict
      semantics selected by profile, never both lumps — last-lump-wins is
      a silent-profile-flip hazard). Same for GAMECONF/SBARDEF/SKYDEFS/
      DEMOLOOP: one each.

## Campaign flow (extended)
- [ ] V-07 Boss-death exits: E1M8/E2M8/E3M8 (zero census exit lines) honour
      `endgame=false` + cross-episode `next` and show tally + chapter card.
      If not honoured: stop, Glenn call — finale lump `donextmap` vs
      explicit `bossaction`. Do not paper over with a death exit.
- [ ] V-08 Secret flow: E1M3→E1M9→E1M4, E2M5→E2M9→E2M6, E3M6→E3M9→E3M7,
      E4M2→E4M9→E4M3; normal exits skip secrets; graph walk visits 36/36
      exactly once (`validate.py` locally, engine walk at bake).
- [ ] V-09 E4M8 ends game (endgame=true); E4 music resolves D_E1M1–D_E1M9
      per map, no missing-lump silence; intermission music defaults intact.
- [ ] V-10 Strict profile: episode select offers E1–E4, ExM8 finales are
      vanilla defaults, pistol-start, director off, replay hash matches
      director-free baseline.

## ID24 surface
- [ ] V-11 Scan all 36 transferred maps: zero things in 36864–36917, zero
      specials in 2048–4095. ID24 vocabulary appears only in original
      seam/annex geometry, specials only from defined 2048–2098, never
      2099–4095, never 270/273–997/1000–1023/ZokumBSP list.
- [ ] V-12 No reset-exit specials (2069–2074) anywhere in Operation flow.
- [ ] V-13 GAMECONF resolution: executable id24, mode retail, iwad name
      only (no path), pwads null — package runs with no external files,
      straight to menu, no BYO/import prompt anywhere.
- [ ] V-14 id24res dependency audit: list every ID24 resource the package
      actually references; each is baked or engine-original. Missing-sprite
      error path never reachable in E1–E4.

## Presentation / audio / demos
- [ ] V-15 DEMOLOOP attract: TITLEPIC→DEMO1→CREDIT→DEMO2→DEMO3→DEMO4,
      melt wipes, any input returns to menu; demo entries run strict
      playsim + director off; DEMO1–4 complete without desync.
- [ ] V-16 SBARDEF bars: screenblocks selects classic/overlay/blank;
      blank final bar during demos; widescreen fill FLOOR7_2; elements
      inside 320-wide virtual space.
- [ ] V-17 Audio: per-lump format sniffed (MUS vs MIDI never assumed),
      dynamic deck crossfades click-free, final bus true-peak ≤ −1.5 dBTP.
- [ ] V-18 Director extended: waves never LOS/<192u/seam/key tile; E1–E4
      pool Doom-I only; same seed → identical waves + replay hash.

## Exclusions (git / package hygiene)
- [ ] V-19 Forbidden scan of anything headed to git: zero .wad/.mus/.mp3/
      .ogg/.wav/.pdf payloads; drafts/docs/scripts/CSVs only.
- [ ] V-20 Byte-exact category-A lumps hash-match source directory entries;
      any category-C rebuilt map listed with pre/post hashes and reason.
