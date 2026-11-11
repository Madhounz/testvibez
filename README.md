# 🛺 تكتك توربو | Tuk-Tuk Turbo: Cairo

A 3D open city game in the browser with a GTA 3 style chase camera, built with Three.js. Drive a tuk-tuk through Cairo, pick up passengers, drop them at landmarks before time runs out, and lose the police when things go wrong.

**Play:** https://madhounz.github.io/testvibez/ (desktop and phone). No build step; Three.js is bundled in `vendor/`. To run locally, serve the folder (for example `python -m http.server`) since browsers block ES modules from `file://`.

## Controls
| Key | Action |
|---|---|
| WASD / Arrows | Drive |
| Space / Shift | Turbo |
| C | Camera (near / far / top) |
| H | Horn |
| M | Mute |
| P / Esc | Pause |

Phones get on-screen buttons.

## How it works
- 🟢 Green marker: a passenger is waiting. Stop next to them.
- 🟡 Yellow marker: their destination. Arrive fast for a tip.
- 🔧 Blue ring: the garage. Repairs cost money, turbo refills free.
- ★ Police stars go up when you crash into cars or speed past the police. Stay out of sight to cool down. If they box you in, you pay a fine.

Landmarks: Khan el Khalili, Al Azhar, Tahrir Square, Cairo Tower, Ramses Station, the Citadel, the Pyramids, Cairo Stadium, and the Nile with its bridges and feluccas.
