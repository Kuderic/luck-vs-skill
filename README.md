# T-248 renders

`panel/`: before (slim 24de6a8) and after, six states and the party, at 1x and 2x, Normal and Larger text, plain and Smooth font. Only `c-raid-rooms-*` differ (the rooms lose their skill line); the other 48 are pixel-identical.

`dps-box/`: the DPS box before and after; all 54 are pixel-identical.

`panel-rewrite/` (part 2, the painted panel): `before/` (slim 7a670dd; no panel file changed by 09e1091) and `after/`, seven states at 1x and 2x, Normal and Larger text, plain and Smooth font; `side-by-side/` puts each pair together, before on the left. The raid loses its Rooms section (ruling 3). With plain font every other render is pixel-identical; with Smooth font 2 to 24 pixels a render differ, single columns at a text's or the chevron's edge (antialiasing fringes). `d-live-defence` shows the card never drew the live Defence line before either.

`panel-compact/` (part 3, compaction): `before/` (slim 7f6f520) and `after/`, the same seven states at 1x and 2x, Normal and Larger text, plain and Smooth font. All 56 are pixel-identical.
