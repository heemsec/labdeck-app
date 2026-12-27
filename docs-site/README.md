# HomeLab Deck site

This folder is the public GitHub Pages site for HomeLab Deck. In the app repository it should live at `docs-site/` on `main`. It is published only when the Pages workflow is started by hand after the first signed release.

The intended address is https://heemsec.github.io/labdeck-app/

Pages:

- `index.html`: landing page
- `privacy.html`: privacy policy, including optional crash reports
- `terms.html`: terms

The site is static. It loads no scripts, cookies, analytics, or third-party fonts. The Pages workflow is `.github/workflows/pages.yml`. It runs only when started by hand after the first signed release. This folder is not named `docs/` and is not edited on a `gh-pages` branch.

## Icons

The site uses the rack 1 icon, the same mark as the app launcher and the Play icon.

- `assets/icons/rack-1.svg`, `rack-1-180.png`, `rack-1-192.png`, `rack-1-512.png`: full mark
- `assets/icons/rack-1-small.svg`, `rack-1-32.png`: small-size variant for 32 px and below
- `assets/icons/favicon.svg`, `favicon-small.svg`, `favicon-32.png`, `apple-touch-icon.png`: browser icons
- `assets/icons/social-preview.png`: 1200 x 630 link preview

The old Pulse-L files were removed.

## Placeholders

- The effective date on `privacy.html` and `terms.html`: `[PLACEHOLDER: EFFECTIVE_DATE ...]`
- The landing page screenshot note is an HTML comment marking where real screenshots go. The CSS layout preview stays until then.

## Theme

The site uses the Graphite palette, the same as the app. Dark is the default. Light is applied only with `prefers-color-scheme: light`. There is no theme toggle and no JavaScript.

Page backgrounds, surfaces, and the hero grid are neutral greys. Violet (`#A99BFA` in dark, `#5A43DB` in light) is the accent for links, the primary button, and focus rings.

## Contrast (WCAG 2.2)

Ratios below were measured from the sRGB relative-luminance formula. Body, links, buttons, and status chips all meet AA for normal text (4.5:1). Many dark-theme pairs also meet AAA (7:1).

### Dark (default)

| Pair | Foreground | Background | Ratio |
| --- | --- | --- | --- |
| Body text on page | `#EDEDEF` | `#0F1012` | 16.28:1 |
| Body text on cards | `#EDEDEF` | `#18191C` | 15.03:1 |
| Muted text on page | `#A3A4AB` | `#0F1012` | 7.66:1 |
| Muted text on cards | `#A3A4AB` | `#18191C` | 7.08:1 |
| Links on page | `#A99BFA` | `#0F1012` | 7.94:1 |
| Links on cards | `#A99BFA` | `#18191C` | 7.33:1 |
| Primary button | `#111018` | `#A99BFA` | 7.88:1 |
| Up chip | `#8FD3C1` | `#263332` | 7.65:1 |
| Slow chip | `#E8B86A` | `#362E22` | 7.32:1 |
| Down chip | `#F48C84` | `#382627` | 6.06:1 |
| Unknown chip | `#A3A4AB` | `#2A2B2E` | 5.70:1 |

### Light (`prefers-color-scheme: light`)

| Pair | Foreground | Background | Ratio |
| --- | --- | --- | --- |
| Body text on page | `#16171A` | `#F6F6F7` | 16.60:1 |
| Body text on cards | `#16171A` | `#FFFFFF` | 17.92:1 |
| Muted text on page | `#565760` | `#F6F6F7` | 6.64:1 |
| Muted text on cards | `#565760` | `#FFFFFF` | 7.17:1 |
| Links on page | `#5A43DB` | `#F6F6F7` | 5.96:1 |
| Links on cards | `#5A43DB` | `#FFFFFF` | 6.44:1 |
| Primary button | `#FFFFFF` | `#5A43DB` | 6.44:1 |
| Primary button, hover | `#FFFFFF` | `#4330C0` | 8.67:1 |
| Up chip | `#0F6E5A` | `#E2EEEB` | 5.20:1 |
| Slow chip | `#8A4B00` | `#F1E9E0` | 5.66:1 |
| Down chip | `#B3261E` | `#F6E5E4` | 5.37:1 |
| Unknown chip | `#565760` | `#EBEBEC` | 6.02:1 |
