---
version: alpha
name: Galery
description: Galery's design system for browsing and viewing photos and videos on Android.
colors:
  primary: "#B7DAFF"
  onPrimary: "#102436"
  background: "#000000"
  surfaceContainerLow: "#131517"
  surfaceContainer: "#1C1C1E"
  surfaceContainerHigh: "#222528"
  surfaceContainerHighest: "#2A2D30"
  onSurface: "#F6F7F8"
  onSurfaceVariant: "#A9AFB5"
  outlineVariant: "#34383C"
  error: "#FFB4AB"
  onDestructive: "#4A0D09"
  destructiveContainer: "#421816"
  onDestructiveContainer: "#FFB4AB"
typography:
  headlineMedium:
    fontSize: 28px
    lineHeight: 36px
    fontWeight: 600
  headlineSmall:
    fontSize: 24px
    lineHeight: 32px
  periodYear:
    fontSize: 28px
    lineHeight: 36px
    fontWeight: 600
  periodMonth:
    fontSize: 20px
    lineHeight: 28px
    fontWeight: 600
  titleLarge:
    fontSize: 22px
    lineHeight: 28px
  titleMedium:
    fontSize: 16px
    lineHeight: 24px
    fontWeight: 500
  titleSmall:
    fontSize: 14px
    lineHeight: 20px
    fontWeight: 500
  bodyLarge:
    fontSize: 16px
    lineHeight: 24px
    letterSpacing: 0.5px
  bodyMedium:
    fontSize: 14px
    lineHeight: 20px
    letterSpacing: 0.25px
  bodySmall:
    fontSize: 12px
    lineHeight: 16px
    letterSpacing: 0.4px
  labelLarge:
    fontSize: 14px
    lineHeight: 20px
    fontWeight: 500
  labelSmall:
    fontSize: 11px
    lineHeight: 16px
    fontWeight: 500
rounded:
  badge: 4px
  thumb: 8px
  tileCover: 12px
  cover: 16px
  panel: 20px
  sheetTop: 24px
spacing:
  tileGap: 2px
  xs: 4px
  sm: 8px
  md: 12px
  lg: 16px
  xl: 24px
  xxl: 32px
sizes:
  iconSmall: 16px
  icon: 20px
  iconLarge: 28px
  visualButton: 40px
  touchTarget: 48px
  dock: 56px
  railWidth: 80px
  sheetMaxWidth: 560px
  editorMaxWidth: 640px
  viewerBarMaxWidth: 440px
components:
  pill-action-primary:
    backgroundColor: "{colors.primary}"
    textColor: "{colors.onPrimary}"
    typography: "{typography.labelLarge}"
  pill-action-destructive:
    backgroundColor: "{colors.destructiveContainer}"
    textColor: "{colors.onDestructiveContainer}"
    typography: "{typography.labelLarge}"
  pill-action-disabled:
    backgroundColor: "rgba(246, 247, 248, 0.08)"
    textColor: "rgba(246, 247, 248, 0.38)"
    typography: "{typography.labelLarge}"
---

## Overview

Galery is an Android photo and video library. Media reaches the screen edges while controls stay inside system insets.

## Colors

Pair `primary` fills with `onPrimary` text. Use the four `surfaceContainer` steps to separate controls, cards, and active segments. Keep the Viewer dark so chrome stays readable over photos and video.

`GalleryPalette` defines semantic roles on top of the base ramp: `scrim`, `glassScrim`, `mediaScrim`, `onMedia`, `onMediaMuted`, `glassBorder`, `glassTintAlpha`, `viewerGlassTint`, `disabledContainer`, `onDisabled`, `destructive`, `onDestructive`, `destructiveContainer`, `onDestructiveContainer`, and `selectionRing`.

## Themes

Settings follow the device theme by default and allow forcing light or dark. Frontmatter records the dark palette.

| Role | Dark | Light |
| --- | --- | --- |
| `primary` | `#B7DAFF` | `#245887` |
| `onPrimary` | `#102436` | `#FFFFFF` |
| `background` | `#000000` | `#F8FAFC` |
| `surfaceContainerLow` | `#131517` | `#F1F4F7` |
| `surfaceContainer` | `#1C1C1E` | `#E8EDF2` |
| `surfaceContainerHigh` | `#222528` | `#DFE6EE` |
| `surfaceContainerHighest` | `#2A2D30` | `#D6E0EA` |
| `onSurface` | `#F6F7F8` | `#141B23` |
| `onSurfaceVariant` | `#A9AFB5` | `#344252` |
| `outlineVariant` | `#34383C` | `#CCD5DF` |
| `error` | `#FFB4AB` | `#9E322D` |
| `onDestructive` | `#4A0D09` | `#FFFFFF` |
| `destructiveContainer` | `#421816` | `#F9DDDB` |
| `onDestructiveContainer` | `#FFB4AB` | `#6B1B17` |
| `glassBorder` | `onSurface` at 8% | `onSurface` at 10% |
| `glassTintAlpha` | `0.74` | `0.80` |

## Typography

Use the platform typeface through `GalleryTypography` and `GalleryText`. Weights stay at 400, 500, and 600 (`headlineMedium`, `periodYear`, and `periodMonth` use SemiBold). Apply `.tabular()` on counts, dates, durations, and numeric readouts so digits align.

`GalleryText` removes letter spacing in RTL layouts to preserve connected scripts, and defaults single-line text to ellipsis overflow. Read frontmatter typography values as `sp` and spacing, shape, and size values as `dp` in Compose.

## Spacing and sizes

Layout spacing follows a 4dp grid (`GallerySpacing`: 4, 8, 12, 16, 24, 32dp) with a 2dp `tileGap` for grid seams.

Interactive controls in `GallerySizes` enforce a 48dp minimum touch target (`touchTarget`). Compact circular controls can render a 40dp `visualButton` centered inside the 48dp hit area. Standard icons draw at 20dp (`icon`), checkmarks at 16dp (`iconSmall`), and loading indicators at 28dp (`iconLarge`).

## Shapes

`GalleryShapes` pairs each surface with a fixed radius: `badge` (4dp), `thumb` (8dp), `tileCover` (12dp), `cover` (16dp), `panel` (20dp), `sheet` (24dp top corners), and `pill` (circle).

## Sampled glass

`GlassBackdrop.kt` renders chrome over live content in screen coordinates so glass aligns across the main window, popups, and sheets. `sampledGlass` clips to the shape, draws the blurred backdrop at full alpha, layers the theme tint at `glassTintAlpha` (0.74 dark, 0.80 light, or 0.72 in the Viewer), draws foreground content, and finishes with a 1dp `glassBorder`. When no backdrop frame is available, the control falls back to the opaque surface fill with the same 1dp border.

Backdrop sampling pauses when the lifecycle drops below `STARTED` and retries after 500ms if a capture throws a runtime error.

## Icons

`GalleryIcons.kt` owns all UI glyphs as 24dp Compose `ImageVector` paths. Directional icons (`ArrowBack`, `Backspace`, `ChevronRight`, `Sort`, `ViewMosaic`, `VolumeOff`, `VolumeUp`, `Undo`, `Redo`) set `autoMirror = true`.

## Motion and interaction

`GalleryMotion` defines two springs: `spatial()` (damping 0.9, stiffness 460) for movement and 0.97 press scale, and `effects()` (damping 1.0, stiffness 620) for color, opacity, and indicator shifts.

Focused controls draw a 2dp `primary` ring via `galleryFocusRing`. Destination entrances via `galleryEntrance` fade from 0.94 to 1.0 over a 4dp rise.

## Shared controls

Shared controls live in `ui/design/GalleryComponents.kt` and are previewed in `ComponentCanvasActivity`:

- `GalleryIconButton`, `GalleryPillAction` (`Standard`, `Primary`, `Destructive`), and `GalleryTextButton`
- `GallerySegment` and `GalleryTabs` with an RTL-aware sliding indicator
- `GallerySwitch`, `GalleryRadioRow`, `GalleryListRow`, `GalleryCard`, and `GalleryDivider`
- `GalleryProgressBar` (4dp tall), `GallerySlider` (RTL-safe, optional center detent with haptic feedback and double-tap reset, plus a dark-media variant), and `GalleryTextField`
- `GalleryPopup`, `GalleryMenuRow`, `GalleryConfirmSheet`, `GalleryLoadingIndicator`, and `GalleryBadge`
