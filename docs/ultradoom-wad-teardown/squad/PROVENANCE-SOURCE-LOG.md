# Provenance / Source Log — UltraDooM Squad (Team I)

16 Dec 2026. Route B clean-room provenance for squad evidence A–H + Team I docs.

## Source identity [verified by every team that measured]

- `DOOM.WAD` Ultimate Doom v1.9ud, 12,408,292 B, IWAD, 2,306 lumps, 36 maps E1–E4
- MD5 `c4fe9fd920207691a9f493668e0a2083`
- SHA-256 `6fdf361847b46228cfebd9f3af09cd844282ac75f3edbb61ca4cb27103ce2e7f`
- Held private: Glenn uploaded to private Drive wad-vault; VM copy `~/workspace/wad-vault-local/DOOM.WAD` dir 700/file 600, never git/shared. Op1 personal pack likewise vault-only (`op1-pack/`, packHash `2507ac2c85a06f449775f658198456ddd93e4fca0da5d78d739335aa5ee36fc1`).
- No official geometry/layouts/coordinates/assets/music payloads in squad outputs: aggregate counts, names, sizes, hashes, header dimensions, structure aggregates + original docs/source/data only. Thing position/angle bytes never emitted (B); palette/colormap values never emitted, hashes only (D); MUS/DMX payloads never extracted, aggregates only (E).
- Prior inputs: `../census/` (Freedoom + DOOM census), `../grammar/`, `../seams/` assumed atlas, `../audio/`, `../op1/`, `../OPERATIONS-MASTER-PLAN.md`; ID24 specs 0.99.2 local research library (F); engine registry read-only via GitHub API at PR #11 head `4f35ef778bfe9649045a805ce97370c4ec375163` (D). No Doom source (linuxdoom/Chocolate/Mocha/Managed/GZDoom) read — Route B.
- Team G: flag-stopped, no folder/deliverable, pending Glenn go-ahead. No engine proof in this log.
- E4 music correction (E): shuffled reuse E4M1=`D_E3M4`,M2=`D_E3M2`,M3=`D_E3M3`,M4=`D_E1M5`,M5=`D_E2M7`,M6=`D_E2M4`,M7=`D_E2M6`,M8=`D_E2M5`,M9=`D_E1M9` — supersedes sequential `D_E1Mx` in F UMAPINFO/prior docs; must-patch before bake.

## Exclusions scan [Team I verified]

- Files listed below: 100 (all squad files except this log itself), 1161837 B
- Forbidden payloads `.wad/.mus/.mp3/.ogg/.pdf/.png/.wav/.jpg/.zip`: 0 
- A–H subtotal before Team I: 98 files, 1,143,349 B.

## Per-file bytes + SHA-256

| File | Bytes | SHA-256 |
|---|---:|---|
| `A-geometry-seams/CHAMBER-ARCHETYPES.md` | 7393 | `2f1980795f23d13e6539ec8a9af275a5b553806a7963b343c455bc66de2bdbd8` |
| `A-geometry-seams/GEOMETRY-EVIDENCE.md` | 8958 | `3b80eca2cb42a47a130d13aa1550c1a378c3cf8f98a49ee188fcddba13ef4a51` |
| `A-geometry-seams/OP1-STITCH-FEASIBILITY.md` | 6732 | `020241a8da1630cbc9bd04161bf6373d4d8913a5066d9f1418980dfbe7613564` |
| `A-geometry-seams/README.md` | 3104 | `5af51a7b23a9e55e379323e65a37fbf5b7567344df8f98d99af2c0f8442e6d53` |
| `A-geometry-seams/SEAM-ATLAS-VERIFIED-E1E4.md` | 8735 | `7fe83d249db6c02261f57822ead942789ccce4ecc583f3f190ee53461059c805` |
| `A-geometry-seams/geometry-per-map.csv` | 14903 | `dd50cee20dd73118e33e1a1e784fc5a8b729fafa4327b3509cc7b8696981e5e8` |
| `A-geometry-seams/geometry-summary.json` | 4332 | `95586493f1bb021aeae52872593d6e248e770319559f3db888d75cc21b479728` |
| `A-geometry-seams/geometry_measure.py` | 22091 | `8f4c920f4e3872c16ab53a538d47e7b603c6b4733c8cb87c23a0716d0e0c8e46` |
| `A-geometry-seams/make_docs.py` | 10523 | `b2381603ea61d1dfed1f45d9314040a53ce12ebe34894834431b994613dd8b5c` |
| `A-geometry-seams/op1-stitch-budgets.csv` | 1426 | `d5a52385f2c6a42ddfa22da9fa5c6dee58e3797923facd31cf800b7087c66c5f` |
| `A-geometry-seams/seam-measured-e1e4.csv` | 9451 | `c3666a213d1a017e3e74d5af841f61dfb7f209e945eab1bc7c30023911c26afe` |
| `B-things-economy-director/README.md` | 2429 | `cf10f907b0668090e1474b65bec8e9d28c0b4aa8e90d89cb5b774e14572e1df7` |
| `B-things-economy-director/REPORT.md` | 18739 | `c8a7dbd68447a678752f1592a93f7c830f63ca846abe2217a8df2cf38a521c01` |
| `B-things-economy-director/data/01-thing-census-by-type-skill.csv` | 83608 | `a3352138ec4f2ad26730c54cef70d2bfdbb33c0e2f394029b5b12125189029c5` |
| `B-things-economy-director/data/02-map-economy.csv` | 33979 | `2fcfbba591ea523e46e06a76076c4558cfd701d08fc77df495de3f12999553e6` |
| `B-things-economy-director/data/03-episode-op-curves.csv` | 6928 | `2163fb22992ea5ea18e924ea954576f47798dea0c8bc624ffab742d9f20e32b9` |
| `B-things-economy-director/data/04-monster-composition.csv` | 38078 | `68afbe483be7ddd492b828e4f5f58f0ca9d21c415b8de4f46dfd937145793eb7` |
| `B-things-economy-director/data/05-weapon-ammo-health-arc.csv` | 7641 | `208a3c6217687d15596bc1e5a90f2523f0127b6cf299ae3789c6d8d02bd10d4c` |
| `B-things-economy-director/data/06-director-budgets-op1.csv` | 3466 | `8a3f1e865e41efe3833afafd437ec73df8705d2c32c401c891075498223fd800` |
| `B-things-economy-director/data/06b-director-budget-scaling-op1-op5.csv` | 1987 | `30720246ebbff0217e99bcf56b369b4d778927256f4dacc730b03ca7ad644074` |
| `B-things-economy-director/data/07-anchor-criteria-op1.csv` | 16539 | `f9e5686cbc50c36b15066cd17cc29bf7b77d564e7b4d9e739d880118f592e412` |
| `B-things-economy-director/data/08-elite-plan-op1.csv` | 1548 | `d6bd34ad2a98e50cd9a8cac76ea07444c5f6d3bcc0a97a8ad8cd3d2dee6c8c99` |
| `B-things-economy-director/data/09-corpse-drop-tuning.csv` | 4446 | `78d849969f5990173774e6102b285148677f8b3f22fd9f4e5a4b4a41a0c674c0` |
| `B-things-economy-director/data/10-thing-type-totals.csv` | 4680 | `2a739ab45a807880cbe52cdc2f473a851b8bcbde5f6b4d46c7566793d29af645` |
| `B-things-economy-director/data/summary.json` | 1779 | `4b2585f88073c54d9953ac80a762196a655f1936b318809e2a4fb32434efe232` |
| `B-things-economy-director/scripts/thing_census.py` | 38690 | `676e504263ed465719ebdb54e71058f85839a20f02d455f0a19e6aef219c0d4e` |
| `B-things-economy-director/scripts/verify.py` | 4649 | `adb67c91ac787f8c9e83d83b3588989e97fe6cfd2f94d0fcdc3ef0d2f154166f` |
| `C-specials-triggers/REPORT.md` | 23816 | `42c4d2ab9c09d2553f9fff9c3ebd11c7e8bfdd0b04e24704c6b8bd5296c19cf9` |
| `C-specials-triggers/global-linedef-specials.csv` | 1898 | `0329415b8eb0791cb00b1f64cc3aae5377679086ae6b4bdab3983b19d5b445ef` |
| `C-specials-triggers/linedef-special-census.csv` | 10628 | `f2b3dc59df6531f409f10124687c66c0e523b5528726fffbaaf9fc74a6c80b77` |
| `C-specials-triggers/make_report.py` | 21685 | `cffc4730e20f394f4928d6a4c9fd324ffc50c5dd4b93e316e2f37f5709df09ef` |
| `C-specials-triggers/per-map-specials.csv` | 6408 | `247eaf2c41ac770224997cf00cdaa3da0db9a7daf5e046b31e74ff123d3fe51b` |
| `C-specials-triggers/sector-special-census.csv` | 4142 | `bee8cdf60b708894e0c09b4a42a808d9ae7577fb1c42feedc1a7839f0e95cb7e` |
| `C-specials-triggers/specials_census.py` | 14500 | `a4803c5315e8b8129988194424c02f843ee47622716995ef8420c553c23fd977` |
| `C-specials-triggers/summary.json` | 3075 | `54ed7a45c5051d51d7c7a5f1b64aa2e16fdd7a2948e1d1e7a746734fa15ee8f5` |
| `D-textures-sprites/D-TEXTURES-SPRITES.md` | 14376 | `8bffed42fd83fb9f40ecea0af653a92d1d142bc1b4cf1103c9af0dff762794b0` |
| `D-textures-sprites/animation-sequences.csv` | 4332 | `9bfabae55dd16cf52391fed69affc943cf2bee9401bc523a038912b44731ec16` |
| `D-textures-sprites/census_textures_sprites.py` | 25251 | `12255c021b7e62df078dacd8058e961b2441e6fad4a1a23e846740c29af2fce3` |
| `D-textures-sprites/flat-usage-by-map.csv` | 21422 | `9ab0bf08298cf6f3e85d85ad19d3bf112aae9994e904b7a42bd9225b54d1c8d2` |
| `D-textures-sprites/flats.csv` | 3581 | `ccd27366fb590bb3e5f50e8ddd52d8750cc47c47d700bafcf4f2230510f44610` |
| `D-textures-sprites/lump-census.csv` | 222579 | `9ab5ae22d94736a31456e28abfe70e4b200e7d2952653596b6492b13f787e90a` |
| `D-textures-sprites/map-usage-summary.csv` | 1577 | `8c5fedece344ec39eee1d933c33c1473341261d09e3516c7291b1ee4559847ef` |
| `D-textures-sprites/namespace-summary.csv` | 570 | `9963413c35d15ecd4442f40d76e87c65d06f9692208244d610e2864d05660f49` |
| `D-textures-sprites/palette-colormap.csv` | 4523 | `393e0f7d281ac73a5e49c14daa052fa2f4b1422935adb5b570d00a5be7b37960` |
| `D-textures-sprites/patches.csv` | 10781 | `bd7ec2d1160b65cfd261b699cbcc2e5b421d62113568573261c3b6d07d3a16c4` |
| `D-textures-sprites/sky-by-map.csv` | 887 | `8bf8dc13e12eb334636b8b708d669a7ad46e27dbae28173e6cd4f54f56e40a2e` |
| `D-textures-sprites/sprite-prefixes.csv` | 3904 | `9edd0411919865f9e6867a99bc930c7af213c5bd4143eff8b8167e1fb9634fea` |
| `D-textures-sprites/sprite-registry-crosscheck.csv` | 1683 | `1e13f4436d6e8bd4ab529f764de76b94c89b78d4cc7e5107d98c536fd048ebfe` |
| `D-textures-sprites/sprites.csv` | 73558 | `293c458c82f33241914181a694878110c0fe870b81f1ff2525b4eb9d47b32936` |
| `D-textures-sprites/summary.json` | 8244 | `c3cdf2636c5b20f5c5823d5a1373ac8aa1fe23fa72a879e7da9671642e4a1ab4` |
| `D-textures-sprites/switch-pairs.csv` | 833 | `4eafa3c223c7a35f7d521bb20dee51fd897bf518dc620489120fdb21dceae0d0` |
| `D-textures-sprites/texture-usage-by-map.csv` | 37466 | `b2f0a71d82463ac3f3879c8654842f8c652d336069448f72dff7e5f7963e26db` |
| `D-textures-sprites/textures.csv` | 14511 | `84f6caa9c012045df8db6c9e465da8f2670a490999fadd6e5decf16bbee6549d` |
| `D-textures-sprites/thing-types-placed.csv` | 1609 | `a9b759178886ef6271ac1d50f380d0f00453a1eecf495f83d30abf0bcf9b4018` |
| `D-textures-sprites/usage-by-episode.csv` | 19879 | `8e021d5fce9a26dde242d5156bbd8684bfa8bfbae8571af3389ffd7a0ac59486` |
| `D-textures-sprites/verify.py` | 3380 | `4f727a49a3b2ff6c1932d349d263cc15d79559dde85eda12764cdcd96b04759e` |
| `E-audio/E-AUDIO-REPORT.md` | 11867 | `cedd63c6b4f17daebba4e5ee6674432aedb93de5f17f9435dbdbf24c8fdde842` |
| `E-audio/audio-entries.csv` | 9657 | `95c9401dbf78ad15aec66631b7d2d17e4862248de67b75db51947370022f4e42` |
| `E-audio/audio_census.py` | 12654 | `300d1122b5ef87627dec84a311544e29e9ee14ccea562133e74e0992dab80c21` |
| `E-audio/bake-manifest-fields.csv` | 3866 | `0a15762530b963b7663c0343b95b669e4e3021d867b99e739beaaa19865b3772` |
| `E-audio/deck-assignment-op1-5.csv` | 12131 | `bda10abfbe950c2996b7ceba822f8313088a7ce1d056b03b2ada816242ece9ec` |
| `E-audio/make_deck_and_manifest.py` | 7454 | `18e8563025c6095cd219b70acacc29810d4b9c3374d27e6570da10862180211e` |
| `E-audio/map-music-mapping.csv` | 3580 | `1d69ad25383aaf29b0cbb3160795ae4b49f770861c903992ae4058999e2c4402` |
| `E-audio/music-census.csv` | 5504 | `fd6effb6a7e584d7c214fb69316525641c93edc87338f1faeac353e65070a69a` |
| `E-audio/sfx-category-map.csv` | 1462 | `7dae53ce8f849d6e49fb7cfd1937daed481617f457b4e5bfa12ec41d8037e4a4` |
| `E-audio/sfx-census.csv` | 9472 | `fc7d03d59ad017166aba5192659db6c4f7aebc4fef420e7d27978e24845b17a9` |
| `E-audio/summary.json` | 1004 | `b51ae2a18e278b1492b833ad2a5657df11778559a967ef455bd87c5d7ded231d` |
| `E-audio/verify.py` | 2914 | `f9e13184593161fa0ff53242d8b3a6ea0dbc5bc45962253c3ae556e76631d8f1` |
| `F-id24-transfer/COMPAT-PROFILES.md` | 3155 | `d11cfc0856056227df51bb2ecce5868d38f18fdc18891023b4436eabb90dfa1a` |
| `F-id24-transfer/DEMOLOOP.json` | 1168 | `a5c06945358c0f2d1cab694d23b92eedaa8a4b537c33bdacf2174150b52e9e9d` |
| `F-id24-transfer/GAMECONF.json` | 768 | `042cd75005027ee7bbf38d50cfea44be7070227b8b20980e74c0ca6bc28c13fa` |
| `F-id24-transfer/MANIFEST.sha256` | 1251 | `c7604734cc79c84a6471d6d957f9563b655c9e3a5d3308396fd25f338b2147d5` |
| `F-id24-transfer/README.md` | 4279 | `a76c01fdd81853af7e776d7cee3ea60befbc3dc3829cc6ba9e6be952471f9e7d` |
| `F-id24-transfer/SBARDEF.json` | 5091 | `36194d7f3f05592e684e7e96b227a8ac0fdb41dacfe109c5a41a9379305d3175` |
| `F-id24-transfer/SKYDEFS.json` | 1183 | `164f8b6312077fd736f7639cbf8b78191bbbb08cf79947c243c81e532f0e4881` |
| `F-id24-transfer/THING-SPECIAL-MAPPING.md` | 2989 | `e2ba910965ea9bd3eaa77c3341a2c5ea3341d1ef10e918b0b6af78d5d3c814d2` |
| `F-id24-transfer/TRANSFER-TABLE.md` | 3381 | `36aa051b6ebf73a6594becf68d31203b76b536f630b699b181a1738c86a9609c` |
| `F-id24-transfer/UMAPINFO.extended.txt` | 8042 | `13bfa000a4abc20962d538ac22ad8aa80e800cbff3dceead4b7772497d39b1bf` |
| `F-id24-transfer/UMAPINFO.strict.txt` | 6905 | `657850869c3cc882b031ea10153788eb7e4a15adb8e57027cca4a8dcf5d898d3` |
| `F-id24-transfer/VALIDATION-CHECKLIST.md` | 4342 | `406aeb6ca3d1c42aad5aa00d1367091b229308554da05a4a0f314a4e8f1a83dd` |
| `F-id24-transfer/generate_drafts.py` | 6833 | `0b484d54ccc834e5ac8edcf4d40db61a2953c515fda23e689cb3a43788e986e8` |
| `F-id24-transfer/special-mapping.csv` | 7930 | `1f4eb88b5348dbaa7fb7e5df6daad392afabc1ec646d5b87ee3ad312b0512b06` |
| `F-id24-transfer/thing-mapping.csv` | 7833 | `531c769e8a289d072dc5e29b822febcdc0dfbb075f530b5a6c1248f746ccc1b4` |
| `F-id24-transfer/validate.py` | 4851 | `7fe95b59a448d9cea47d04641011854d68d3bf315194b81ea199585c8c8e3b2f` |
| `H-bake-reassembly/HANDOFF-laptop-android.md` | 3916 | `a839e00685ac434d36a65a1a7c7ad3078936853f8857ac8d32ce64f56c931830` |
| `H-bake-reassembly/README.md` | 5309 | `d2cac4fc3a7e0b32fd5e349be9c27c9ef550ffb77741ab32e57802eacf4c54ad` |
| `H-bake-reassembly/build_op1_pack.py` | 13332 | `20e49ef9eb9759f14d6d576fc19beaa96313ec7fd38901d3808d0ba32f582522` |
| `H-bake-reassembly/data/checkpoint.json` | 820 | `05608184359b58fc3b9f295f3392f207a9cb4d94524f094e58802ffce8b61d05` |
| `H-bake-reassembly/data/corpse.json` | 733 | `976cb6e19ce1e0af0767b4c08fe43226e59f6f8082b91fde2105a144ad2fd082` |
| `H-bake-reassembly/data/director.json` | 1877 | `8d8ee8b46151ded42d7839a750a6d1c61d7af9b3862e77d6ca49378266a8ca35` |
| `H-bake-reassembly/data/op1-sequence.json` | 3413 | `d203df0f538ec35b6531c02f2395e729600e16e8406e978bfdbd13513e44face` |
| `H-bake-reassembly/data/seam-transit.json` | 4888 | `02c1e85dab40e73d342a85017e299bd37210ed8d8c72908653e6ab96496187e8` |
| `H-bake-reassembly/forbidden-scan.txt` | 3504 | `4ee547b311d53a6c85ecb7c055ab91502db78fc7bb08ccd2e9134eec7f8d9906` |
| `H-bake-reassembly/negative-tests.log` | 471 | `5294b3ddc2a77bdde1dbb6f18ae4e448ce1c0359bcc6339b4b20f49955feaba1` |
| `H-bake-reassembly/pack-manifest.json` | 12505 | `dafeb0fd6a628e81c4ce6f888f42927e13c8447bf7d7afcbfa632bff62b2e902` |
| `H-bake-reassembly/putback-proof.json` | 2678 | `42cb9bf45e717365643e7b3cda118a54d4e734afa7a95b0414d5cf004949b8af` |
| `H-bake-reassembly/verify-run.log` | 429 | `0e93b7ab1977410308c700334e35e429c58aeef240a84cd7c31a6d7f7bb741eb` |
| `H-bake-reassembly/verify_pack.py` | 9976 | `5e0cae95529d6859537a9045865780fd5b0f5fd05c7f06c52e14417d9e420e5e` |
| `INDEX.md` | 6954 | `b606ee6b723f3f6ead123c89b330cf685e078a0ae1a7f0c8b9e8e27a1166a6d0` |
| `SQUAD-CONSOLIDATED.md` | 11534 | `6192496a53cfa78af5929d72a0da39e59a75b9850f0bce373f9c6f8391e281c3` |
