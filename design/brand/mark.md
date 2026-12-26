# The Tend mark: minimum sizes and clear space

The mark is three polygons in a 100 x 100 viewport (`app/src/main/res/drawable/gt_mark.xml`,
and the same geometry drawn in code by `GtMark` in `Tacto.kt`).

## The measurements it is built on

| what | units (of 100) | note |
| --- | --- | --- |
| drawn content | x 14 to 86, y 8 to 92 | the shape does not reach the edge of its box |
| content box | 72 wide, 84 tall | 72% x 84% of the box |
| built-in margin | 14 left/right, 8 top/bottom | why a 24dp icon does not look 24dp |
| stroke | 12 | the thickness of every bar: 62 to 74, 74 to 86, and so on |

**The clear-space unit is the mark's own stroke: 12 units, 12% of the box.** Nothing is
placed inside that ring. It is not a round number and it is not a guess: it is the width
the mark already draws with, so the space around it matches the weight inside it.

Clear space at the two sizes we use: 96dp x 12% = 11.5dp, and 24dp x 12% = 2.9dp.

## Minimum sizes

| version | minimum box | stroke at that size | why |
| --- | --- | --- | --- |
| three-tone (light, mid, dark) | 24dp | 2.9dp | below 24dp the three tones stop separating and the mark reads as a blob |
| single-tone silhouette | 18dp | 2.2dp | one colour survives smaller, but 2dp is the floor for a stroke that has to stay a stroke |
| never | 16dp | 1.9dp | under this the shape is a smudge at any distance |

Scale the mark, never redraw it. The three tones are the theme's own greys: `#E0E0E0`,
`#A0A0A0`, `#5F5F5F`.

## Where it is used, and what each placement gets

1. **Splash, 96dp** (`GtMark(96.dp)` in `Motion.kt`, on black). Well above the floor.
   Clear space 11.5dp on every side, which the splash already leaves.
2. **Notification small icon, a 24dp slot** (`R.drawable.gt_mark`, `Reminders.kt` and
   `Updater.kt`). This is the tight one. Android draws small icons as a single-colour
   silhouette in a 24dp box, and our vector's own 14% margin means the visible mark is
   only about 17dp across, under the 24dp floor for the three-tone mark. The fix is a
   notification-only vector with the viewport cropped to the drawn content, so the mark
   fills the slot it is given. Not changed yet: it changes what the icon looks like on
   his phone, so it waits for his word.

There is no mark in the home header. The header is the avatar, the greeting, the date and
the search button.

## Rules that follow from the table

- Do not place the mark below 24dp three-tone or 18dp single-tone.
- Keep 12% of the mark's width clear on every side, and never let type or a border enter
  that ring.
- On a colour that is not black, use the single-tone version; the three tones are built
  for black and lose their separation on light backgrounds.
