# Seasonal owls — design (short)

**Why.** A small seasonal moment: the owl dresses for the time of year, the same in the Android app, the webapp and
the website.

## Decided by the owner
- Level 2: the owl's face wears the occasion's extra wherever the face shows (Android Home's top bar, the webapp's
  top bar, both launch intros, the website's main heading); the launch intro also shows a greeting line under the
  shelf line.
- Occasions and extras (mockup approved): Christmas (Santa hat; the pompom has a border so it shows), Three Kings' Day
  (crown), Carnival (mask, feathers, confetti), Easter (painted egg, flower), Winter (scarf, snowflakes), Spring
  (flowers, butterfly), Summer (sunglasses, sun), Autumn (leaves).
- English names only: "Three Kings' Day", "Carnival".
- Special days win over seasons.
- The reading owl (empty screens, sign-in) and the website's other pages stay plain.

## Rules (builder's calls, from the approved mockup)
- Local date. Christmas 1–31 Dec; Three Kings' Day 1–6 Jan; Carnival Saturday–Tuesday before Ash Wednesday
  (Easter − 50 to − 47); Easter Good Friday–Easter Monday (Easter − 2 to + 1); Easter by the Gregorian computus.
- Otherwise the season by whole months: winter Dec–Feb, spring Mar–May, summer Jun–Aug, autumn Sep–Nov; flipped by six
  months where the device's time zone is in the southern hemisphere (a fixed list of zones, the same in both apps).
- Greetings: "Merry Christmas, happy reading", "Happy Three Kings' Day", "Happy Carnival!", "Happy Easter, happy
  reading", "Cosy winter reading", "Spring is here, happy reading", "Happy summer reading", "Autumn reading weather".

## Approach
The extras are shapes in `art/owl/owl.py`; `scripts/build-owl.py` generates them into the Compose ImageVectors, the
web module and `docs/owl-face-<id>.svg`, so all three draw the same owl. The date rule is written three times (Kotlin; TypeScript for the
webapp; plain JavaScript in `docs/occasion.js` for the website), each tested against the same table of dates.
