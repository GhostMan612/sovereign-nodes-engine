#!/usr/bin/env python3
"""
Clean-room aggregate teardown: Doom-format WAD sprites (S_START..S_END),
PLAYPAL and COLORMAP.

Reads private WADs from ~/workspace/wad-vault-local/ (override with --vault).
Writes ONLY aggregate statistics (counts, distributions, means) as CSV to
--out. No lump payload, no per-pixel data, no full palette/colormap tables,
and no decoded images are emitted. Sprite picture lumps are parsed only for
their 8-byte header (width/height/left/top) and post structure counts
(opaque pixel count, column/post counts) -- pixel indices are tallied in
aggregate histograms and discarded.

Usage: python3 analyze_sprites_palette.py [--vault DIR] [--out DIR]
"""
import argparse, colorsys, csv, hashlib, math, os, re, statistics, struct
from collections import Counter, defaultdict

SPRITE_RE = re.compile(r'^([A-Z0-9]{4})([A-Z\[\]\\])([0-8])(?:([A-Z\[\]\\])([0-8]))?$')

def read_wad(path):
    with open(path, 'rb') as f:
        data = f.read()
    magic, n, off = struct.unpack_from('<4sii', data, 0)
    if magic not in (b'IWAD', b'PWAD'):
        return None
    lumps = []
    for i in range(n):
        pos, size, name = struct.unpack_from('<ii8s', data, off + 16 * i)
        lumps.append((name.split(b'\0')[0].decode('ascii', 'replace'), pos, size))
    return magic.decode(), data, lumps

def pct(vals, q):
    if not vals: return ''
    s = sorted(vals); k = (len(s) - 1) * q
    lo, hi = math.floor(k), math.ceil(k)
    return round(s[lo] if lo == hi else s[lo] * (hi - k) + s[hi] * (k - lo), 2)

def dist(vals):
    vals = list(vals)
    if not vals: return dict(n=0)
    return dict(n=len(vals), min=round(min(vals),3), p10=pct(vals, .1), p25=pct(vals, .25),
                median=pct(vals, .5), mean=round(statistics.fmean(vals), 2),
                p75=pct(vals, .75), p90=pct(vals, .9), p99=pct(vals, .99), max=round(max(vals),3))

def parse_picture(data, pos, size):
    """Return header + post-structure aggregates; None if malformed."""
    if size < 8: return None
    w, h, left, top = struct.unpack_from('<hhhh', data, pos)
    if w <= 0 or h <= 0 or w > 4096 or h > 4096 or 8 + 4 * w > size:
        return dict(width=w, height=h, left=left, top=top, malformed=1)
    opaque = posts = cols_with_posts = max_post = 0
    hist = Counter(); pix_bytes = bytearray(); structure = []
    tall = h > 254  # tall-sprite post encoding may wrap topdelta; count only
    for x in range(w):
        coloff = struct.unpack_from('<i', data, pos + 8 + 4 * x)[0]
        if coloff < 0 or coloff >= size: continue
        p = pos + coloff; end = pos + size; col_posts = 0; guard = 0
        while p < end and guard < 10000:
            guard += 1
            topdelta = data[p]
            if topdelta == 0xFF: break
            if p + 2 > end: break
            length = data[p + 1]
            # post: topdelta, length, pad, pixels[length], pad
            pix = data[p + 3:p + 3 + length]
            opaque += len(pix); posts += 1; col_posts += 1
            max_post = max(max_post, length)
            hist.update(pix); pix_bytes += pix; structure.append((topdelta, length))
            p += 4 + length
        if col_posts: cols_with_posts += 1
    return dict(width=w, height=h, left=left, top=top, malformed=0,
                opaque=opaque, posts=posts, cols_with_posts=cols_with_posts,
                max_post=max_post, tall=int(tall), hist=hist,
                pix_bytes=bytes(pix_bytes), structure=tuple(structure))

def main():
    ap = argparse.ArgumentParser()
    ap.add_argument('--vault', default=os.path.expanduser('~/workspace/wad-vault-local'))
    ap.add_argument('--out', default=os.path.dirname(os.path.abspath(__file__)))
    a = ap.parse_args(); os.makedirs(a.out, exist_ok=True)
    files = sorted(f for f in os.listdir(a.vault) if f.lower().endswith('.wad'))
    sprite_rows, prefix_rows, frame_rows, size_rows = [], [], [], []
    pal_rows, shift_rows, hue_rows, ramp_rows, cmap_rows, inv_rows = [], [], [], [], [], []
    ramp_detail_rows, offset_rows = [], []
    sprite_pixels = {}  # wad -> {name: (header, post-structure, pixel bytes)} in-memory only
    usage_rows, scope_rows = [], []
    pal_hashes, cmap_hashes = {}, {}

    for fn in files:
        r = read_wad(os.path.join(a.vault, fn))
        if not r: continue
        magic, data, lumps = r
        names = [n for n, _, _ in lumps]
        has_s = 'S_START' in names and 'S_END' in names
        scope_rows.append(dict(wad=fn, type=magic, lumps=len(lumps),
            has_s_start_end=int(has_s),
            has_ss_start_end=int('SS_START' in names),
            has_playpal=int('PLAYPAL' in names), has_colormap=int('COLORMAP' in names),
            has_tranmap=int('TRANMAP' in names)))
        if not has_s:
            continue
        si, ei = names.index('S_START'), names.index('S_END')
        sprites = lumps[si + 1:ei]
        parsed, malformed, nonconforming = [], 0, []
        for name, pos, size in sprites:
            pic = parse_picture(data, pos, size)
            if pic is None or pic.get('malformed'):
                malformed += 1; continue
            m = SPRITE_RE.match(name)
            if not m: nonconforming.append(name)
            parsed.append((name, size, pic, m))

        # ---- naming / rotations / mirroring ----
        lump_rot = Counter(); view_rot = Counter(); mirrored = single = omni = 0
        prefixes = defaultdict(list)          # prefix -> [(frame,rot,mirrored?)]
        frames_seen = Counter()
        for name, size, pic, m in parsed:
            if not m: continue
            pre, f1, r1, f2, r2 = m.groups()
            frames_seen[f1] += 1
            lump_rot[r1] += 1; view_rot[r1] += 1
            prefixes[pre].append((f1, int(r1)))
            if r2 is not None:
                mirrored += 1; view_rot[r2] += 1; frames_seen[f2] += 1
                prefixes[pre].append((f2, int(r2)))
            elif r1 == '0': omni += 1
            else: single += 1
        # completeness per (prefix, frame): views present
        pf = defaultdict(set)
        for pre, lst in prefixes.items():
            for fr, rot in lst: pf[(pre, fr)].add(rot)
        cat = Counter()
        for (pre, fr), rots in pf.items():
            if rots == {0}: cat['omni_0_only'] += 1
            elif rots == set(range(1, 9)): cat['full_1_8'] += 1
            elif rots == {1}: cat['front_1_only'] += 1
            elif 0 in rots: cat['mixed_0_and_directional'] += 1
            else: cat['partial_directional'] += 1
        # per-prefix frame-letter span / gaps
        gap_prefixes = 0; frame_counts = []
        for pre, lst in prefixes.items():
            letters = sorted({f for f, _ in lst if 'A' <= f <= 'Z'})
            frame_counts.append(len({f for f, _ in lst}))
            if letters and [chr(c) for c in range(ord(letters[0]), ord(letters[-1]) + 1)] != letters:
                gap_prefixes += 1
            prefix_rows.append(dict(wad=fn, prefix=pre, lumps=sum(1 for n,_,_,m in parsed if m and m.group(1)==pre),
                frames=len({f for f,_ in lst}),
                frame_letters=''.join(sorted({f for f,_ in lst})),
                rotations=''.join(str(x) for x in sorted({r for _,r in lst}))))
        for (pre, fr), rots in sorted(pf.items()):
            frame_rows.append(dict(wad=fn, prefix=pre, frame=fr,
                rotations=''.join(str(x) for x in sorted(rots)), n_views=len(rots),
                category=('omni_0_only' if rots == {0} else
                          'full_1_8' if rots == set(range(1,9)) else
                          'front_1_only' if rots == {1} else
                          'mixed_0_and_directional' if 0 in rots else 'partial_directional')))

        # ---- geometry / posts / palette-index usage (aggregate) ----
        W=[p['width'] for _,_,p,_ in parsed]; H=[p['height'] for _,_,p,_ in parsed]
        L=[p['left'] for _,_,p,_ in parsed]; T=[p['top'] for _,_,p,_ in parsed]
        # anchor ratios: left/width (horizontal anchor), top/height (vertical anchor;
        # Doom top = rows above origin, so top/height ~1 means feet at origin)
        lr=[p['left']/p['width'] for _,_,p,_ in parsed if p['width']]
        tr=[p['top']/p['height'] for _,_,p,_ in parsed if p['height']]
        cov=[p['opaque']/(p['width']*p['height']) for _,_,p,_ in parsed if p['width']*p['height']]
        lump_bytes=[s for _,s,_,_ in parsed]
        total_hist = Counter()
        for _,_,p,_ in parsed: total_hist.update(p['hist'])
        total_opaque = sum(total_hist.values())
        usage_rows.append(dict(wad=fn, opaque_pixels=total_opaque,
            distinct_palette_indices_used=len(total_hist),
            indices_never_used_in_sprites=256-len(total_hist),
            top10_index_share_pct=round(100*sum(c for _,c in total_hist.most_common(10))/total_opaque,2) if total_opaque else '',
            index0_share_pct=round(100*total_hist.get(0,0)/total_opaque,3) if total_opaque else '',
            index255_share_pct=round(100*total_hist.get(255,0)/total_opaque,3) if total_opaque else ''))
        for metric, vals in [('width',W),('height',H),('left_offset',L),('top_offset',T),
                             ('left_over_width',lr),('top_over_height',tr),
                             ('opaque_coverage_frac',cov),('lump_bytes',lump_bytes),
                             ('posts_per_sprite',[p['posts'] for _,_,p,_ in parsed]),
                             ('opaque_pixels_per_sprite',[p['opaque'] for _,_,p,_ in parsed])]:
            d = dist(vals); d.update(wad=fn, metric=metric); size_rows.append(d)
        # size buckets
        buckets = Counter()
        for w,h in zip(W,H):
            m = max(w,h)
            buckets['<=16' if m<=16 else '17-32' if m<=32 else '33-64' if m<=64 else
                    '65-128' if m<=128 else '129-256' if m<=256 else '>256'] += 1
        sprite_rows.append(dict(wad=fn, type=magic, sprite_lumps=len(sprites),
            parsed=len(parsed), malformed=malformed,
            nonconforming_names=len(nonconforming),
            nonconforming_examples=';'.join(nonconforming[:8]),
            prefixes=len(prefixes), prefix_frame_pairs=len(pf),
            frame_letters_used=''.join(sorted(frames_seen)),
            mirrored_pair_lumps=mirrored, mirrored_pct=round(100*mirrored/max(len(parsed),1),1),
            omni_rot0_lumps=omni, single_directional_lumps=single,
            lump_rotations=' '.join(f'{k}:{lump_rot[k]}' for k in sorted(lump_rot)),
            view_rotations=' '.join(f'{k}:{view_rot[k]}' for k in sorted(view_rot)),
            completeness=' '.join(f'{k}:{v}' for k,v in sorted(cat.items())),
            prefixes_with_frame_letter_gaps=gap_prefixes,
            frames_per_prefix_median=pct(frame_counts,.5),
            frames_per_prefix_max=max(frame_counts) if frame_counts else '',
            size_buckets_maxdim=' '.join(f'{k}:{buckets[k]}' for k in
                ['<=16','17-32','33-64','65-128','129-256','>256']),
            tall_over_254=sum(p['tall'] for _,_,p,_ in parsed),
            left_negative=sum(1 for x in L if x<0), top_negative=sum(1 for x in T if x<0),
            left_gt_width=sum(1 for _,_,p,_ in parsed if p['left']>p['width']),
            top_gt_height=sum(1 for _,_,p,_ in parsed if p['top']>p['height'])))

        sprite_pixels[fn] = {name: ((p['width'],p['height'],p['left'],p['top']),
                                    p['structure'], p['pix_bytes'])
                             for name,_,p,_ in parsed}
        # offset groups: negative-offset (HUD-weapon-style anchoring) vs the rest
        for gname, grp in [('negative_offset', [p for _,_,p,_ in parsed if p['left']<0 or p['top']<0]),
                           ('nonnegative_offset', [p for _,_,p,_ in parsed if p['left']>=0 and p['top']>=0]),
                           ('top_gt_height', [p for _,_,p,_ in parsed if p['top']>p['height']])]:
            if grp:
                offset_rows.append(dict(wad=fn, group=gname, sprites=len(grp),
                    width_median=pct([p['width'] for p in grp],.5),
                    height_median=pct([p['height'] for p in grp],.5),
                    left_median=pct([p['left'] for p in grp],.5),
                    top_median=pct([p['top'] for p in grp],.5)))
        # ---- PLAYPAL ----
        lump_map = {n:(p,s) for n,p,s in lumps}
        palettes = []
        if 'PLAYPAL' in lump_map:
            p,s = lump_map['PLAYPAL']; raw = data[p:p+s]
            pal_hashes[fn] = hashlib.sha256(raw).hexdigest()[:16]
            npal = s // (256*3)
            for i in range(npal):
                palettes.append([tuple(raw[i*768+j*3:i*768+j*3+3]) for j in range(256)])
            base = palettes[0]
            lum = [0.2126*r+0.7152*g+0.0722*b for r,g,b in base]
            hsv = [colorsys.rgb_to_hsv(r/255,g/255,b/255) for r,g,b in base]
            dup = 256 - len(set(base))
            pal_rows.append(dict(wad=fn, playpal_bytes=s, palettes=npal,
                remainder_bytes=s-npal*768, sha256_16=pal_hashes[fn],
                distinct_colors_pal0=len(set(base)), duplicate_slots_pal0=dup,
                black_slots=sum(1 for c in base if c==(0,0,0)),
                white_slots=sum(1 for c in base if c==(255,255,255)),
                grayscale_slots=sum(1 for r,g,b in base if r==g==b),
                near_gray_sat_lt_0p08=sum(1 for _,sat,_ in hsv if sat<0.08),
                mean_luminance=round(statistics.fmean(lum),1),
                median_luminance=round(statistics.median(lum),1),
                mean_saturation=round(statistics.fmean(sat for _,sat,_ in hsv),3),
                dark_lum_lt_32=sum(1 for x in lum if x<32),
                bright_lum_gt_200=sum(1 for x in lum if x>200)))
            # hue families (saturated colours only), 12 x 30-degree bins
            bins = Counter(); sat_n = 0
            for (hue,sat,val),(r,g,b) in zip(hsv,base):
                if sat >= 0.15 and val >= 0.05:
                    bins[int(hue*12)%12] += 1; sat_n += 1
            names12 = ['red','orange','yellow','yellow-green','green','green-cyan',
                       'cyan','azure','blue','violet','magenta','rose']
            for i in range(12):
                hue_rows.append(dict(wad=fn, hue_bin=i, family=names12[i],
                    deg_range=f'{i*30}-{i*30+29}', slots=bins[i],
                    pct_of_saturated=round(100*bins[i]/sat_n,1) if sat_n else ''))
            hue_rows.append(dict(wad=fn, hue_bin='', family='saturated_total_sat>=0.15',
                                 deg_range='', slots=sat_n, pct_of_saturated=100.0))
            # ramp detection: maximal contiguous runs >=4, hue spread small
            # (or all near-gray), luminance strictly monotonic
            def ramp_ok(idxs):
                ls = [lum[i] for i in idxs]
                if not (all(x<y for x,y in zip(ls,ls[1:])) or
                        all(x>y for x,y in zip(ls,ls[1:]))): return False
                sats = [hsv[i][1] for i in idxs]
                if max(sats) < 0.12: return True
                hues = [hsv[i][0]*360 for i,sat in zip(idxs,sats) if sat>=0.12]
                if len(hues) < 2: return True
                # circular spread via max gap
                hs = sorted(hues); gaps = [hs[i+1]-hs[i] for i in range(len(hs)-1)] + [hs[0]+360-hs[-1]]
                return 360 - max(gaps) <= 40
            runs = []; start = 0
            for i in range(1, 257):
                if i == 256 or not ramp_ok(list(range(start, i+1))):
                    if i - start >= 4: runs.append((start, i-1))
                    start = i if i < 256 else start
                    # restart check: a run may begin at i-? keep simple/greedy
            covered = sum(b2-b1+1 for b1,b2 in runs)
            ramp_rows.append(dict(wad=fn, ramp_runs_ge4=len(runs),
                slots_in_ramps=covered, pct_slots_in_ramps=round(100*covered/256,1),
                longest_run=max((b2-b1+1 for b1,b2 in runs), default=0),
                run_ranges=' '.join(f'{b1}-{b2}' for b1,b2 in runs)))
            for b1,b2 in runs:
                idxs=list(range(b1,b2+1))
                sat_idx=[i for i in idxs if hsv[i][1]>=0.12]
                if sat_idx:
                    mx=statistics.fmean(math.cos(hsv[i][0]*2*math.pi) for i in sat_idx)
                    my=statistics.fmean(math.sin(hsv[i][0]*2*math.pi) for i in sat_idx)
                    mean_hue=round(math.degrees(math.atan2(my,mx))%360)
                else: mean_hue=''
                ramp_detail_rows.append(dict(wad=fn, range=f'{b1}-{b2}', length=b2-b1+1,
                    direction='brightening' if lum[b2]>lum[b1] else 'darkening',
                    mean_hue_deg=mean_hue,
                    mean_saturation=round(statistics.fmean(hsv[i][1] for i in idxs),2),
                    lum_first=round(lum[b1]), lum_last=round(lum[b2])))
            # palette shifts vs palette 0
            roles = {**{i:'damage_red' for i in range(1,9)},
                     **{i:'pickup_gold' for i in range(9,13)}, 13:'radsuit_green'}
            for i in range(1, npal):
                deltas = [(palettes[i][j][0]-base[j][0], palettes[i][j][1]-base[j][1],
                           palettes[i][j][2]-base[j][2]) for j in range(256)]
                changed = sum(1 for d in deltas if d != (0,0,0))
                mag = [math.sqrt(sum(x*x for x in d)) for d in deltas]
                shift_rows.append(dict(wad=fn, palette=i, role=roles.get(i,'other'),
                    changed_slots=changed, changed_pct=round(100*changed/256,1),
                    mean_dR=round(statistics.fmean(d[0] for d in deltas),1),
                    mean_dG=round(statistics.fmean(d[1] for d in deltas),1),
                    mean_dB=round(statistics.fmean(d[2] for d in deltas),1),
                    mean_delta_mag=round(statistics.fmean(mag),1),
                    max_delta_mag=round(max(mag),1),
                    mean_result_R=round(statistics.fmean(c[0] for c in palettes[i]),1),
                    mean_result_G=round(statistics.fmean(c[1] for c in palettes[i]),1),
                    mean_result_B=round(statistics.fmean(c[2] for c in palettes[i]),1)))
        # ---- COLORMAP ----
        if 'COLORMAP' in lump_map and palettes:
            p,s = lump_map['COLORMAP']; raw = data[p:p+s]
            cmap_hashes[fn] = hashlib.sha256(raw).hexdigest()[:16]
            nmaps = s // 256; base = palettes[0]
            lum = [0.2126*r+0.7152*g+0.0722*b for r,g,b in base]
            maps = [list(raw[i*256:(i+1)*256]) for i in range(nmaps)]
            prev_mean = None; mono_violations = 0
            for i, mp in enumerate(maps):
                out_lum = [lum[mp[j]] for j in range(256)]
                mean_out = statistics.fmean(out_lum)
                if i <= 31 and prev_mean is not None and mean_out > prev_mean + 1e-9:
                    mono_violations += 1
                if i <= 31: prev_mean = mean_out
                # how many inputs darken / stay / brighten vs identity
                darker = sum(1 for j in range(256) if out_lum[j] < lum[j]-0.5)
                same = sum(1 for j in range(256) if abs(out_lum[j]-lum[j]) <= 0.5)
                cmap_rows.append(dict(wad=fn, map=i,
                    role=('light_brightest' if i==0 else 'light' if i<31 else
                          'light_darkest' if i==31 else 'invulnerability' if i==32 else
                          'extra_33' if i==33 else 'other'),
                    identity_slots=sum(1 for j in range(256) if mp[j]==j),
                    distinct_outputs=len(set(mp)),
                    mean_output_luminance=round(mean_out,1),
                    mean_luminance_ratio=round(mean_out/statistics.fmean(lum),3),
                    darker_slots=darker, same_lum_slots=same,
                    brighter_slots=256-darker-same,
                    maps_to_index0=sum(1 for j in range(256) if mp[j]==0),
                    output_grayscale_slots=sum(1 for j in range(256)
                        if base[mp[j]][0]==base[mp[j]][1]==base[mp[j]][2])))
            # invuln / extra-map characterisation vs base luminance ordering
            for i in (32, 33):
                if i < nmaps:
                    mp = maps[i]
                    # correlation of output luminance with input luminance
                    xs, ys = lum, [lum[mp[j]] for j in range(256)]
                    mx, my = statistics.fmean(xs), statistics.fmean(ys)
                    cov_ = sum((x-mx)*(y-my) for x,y in zip(xs,ys))
                    denom = math.sqrt(sum((x-mx)**2 for x in xs)*sum((y-my)**2 for y in ys))
                    corr = cov_/denom if denom else 0.0  # constant map (e.g. all-zero)
                    inv_rows.append(dict(wad=fn, map=i, colormap_bytes=s, maps=nmaps,
                        remainder_bytes=s-nmaps*256, sha256_16=cmap_hashes[fn],
                        light_maps_mean_lum_monotonic_violations=mono_violations,
                        output_lum_vs_input_corr=round(corr,3),
                        distinct_outputs=len(set(mp)),
                        grayscale_output_slots=sum(1 for j in range(256)
                            if base[mp[j]][0]==base[mp[j]][1]==base[mp[j]][2]),
                        note='negative corr = inverted luminance (invuln-style)'))

    def write(name, rows):
        if not rows: return
        with open(os.path.join(a.out, name), 'w', newline='') as f:
            w = csv.DictWriter(f, fieldnames=list(rows[0].keys())); w.writeheader(); w.writerows(rows)
        print(name, len(rows), 'rows')
    write('scope.csv', scope_rows); write('sprites_summary.csv', sprite_rows)
    write('sprite_prefixes.csv', prefix_rows); write('sprite_frames.csv', frame_rows)
    write('sprite_size_distributions.csv', size_rows)
    write('sprite_palette_index_usage.csv', usage_rows)
    write('playpal_summary.csv', pal_rows); write('playpal_shifts.csv', shift_rows)
    write('palette_hue_families.csv', hue_rows); write('palette_ramps.csv', ramp_rows)
    write('colormap_maps.csv', cmap_rows); write('colormap_special.csv', inv_rows)
    write('palette_ramp_detail.csv', ramp_detail_rows); write('sprite_offset_groups.csv', offset_rows)
    cross=[]
    wads=sorted(sprite_pixels)
    for i,a_ in enumerate(wads):
        for b_ in wads[i+1:]:
            A,B=sprite_pixels[a_],sprite_pixels[b_]; common=set(A)&set(B)
            tot=agree=0; diff=0
            for nm in common:
                pa,pb=A[nm][2],B[nm][2]
                if len(pa)==len(pb):
                    tot+=len(pa); agree+=sum(1 for x,y in zip(pa,pb) if x==y); diff+=pa!=pb
            cross.append(dict(wad_a=a_, wad_b=b_, common_names=len(common),
                only_a=len(set(A)-set(B)), only_b=len(set(B)-set(A)),
                header_identical=sum(1 for nm in common if A[nm][0]==B[nm][0]),
                post_structure_identical=sum(1 for nm in common if A[nm][1]==B[nm][1]),
                sprites_with_any_pixel_index_diff=diff,
                pixel_index_agreement_pct=round(100*agree/tot,3) if tot else ''))
    write('cross_wad_sprites.csv', cross)
    print('PLAYPAL sha16:', pal_hashes); print('COLORMAP sha16:', cmap_hashes)

if __name__ == '__main__':
    main()
