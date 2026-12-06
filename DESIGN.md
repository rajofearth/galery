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
typography:
  headlineMedium:
    fontSize: 28px
    lineHeight: 36px
    fontWeight: 700
  headlineSmall:
    fontSize: 24px
    lineHeight: 32px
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
  cover: 16px
  tileCover: 12px
  panel: 20px
spacing:
  inset: 16px
  gap: 8px
  separation: 12px
components:
  pill-action-primary:
    backgroundColor: "{colors.primary}"
    textColor: "{colors.onPrimary}"
    typography: "{typography.labelLarge}"
  pill-action-disabled:
    backgroundColor: "{colors.surfaceContainerHighest}"
    textColor: "{colors.onSurfaceVariant}"
    typography: "{typography.labelLarge}"
---

## Overview

Galery is an Android photo and video library. Media extends to the screen edges while the controls stay inside the system insets.

## Colors

Pair the primary fill with on-primary text. Use the surface container steps to distinguish controls and selected states. Keep the Viewer dark so its chrome stays legible over photos and video.

## Themes

Start in dark mode. Settings can choose light, dark, or follow the device theme. Frontmatter records the dark baseline.

| Role | Light |
| --- | --- |
| `primary` | `#245887` |
| `onPrimary` | `#FFFFFF` |
| `background` | `#F8FAFC` |
| `surfaceContainerLow` | `#F1F4F7` |
| `surfaceContainer` | `#E8EDF2` |
| `surfaceContainerHigh` | `#DFE6EE` |
| `surfaceContainerHighest` | `#D6E0EA` |
| `onSurface` | `#141B23` |
| `onSurfaceVariant` | `#344252` |
| `outlineVariant` | `#CCD5DF` |
| `error` | `#9E322D` |

## Typography

Use the platform typeface through `GalleryTypography` and `GalleryText`. Use label styles for controls, body for descriptive text, and title styles for headings. The frontmatter uses CSS units for export. Read typography dimensions as sp and shape and spacing dimensions as dp when working in Compose.

## Layout

Use a floating capsule dock in compact windows and a side rail in wide windows. Use the same header and dock gradients in both themes, tinted by the active background color.

## Elevation & Depth

Use the shared sampled glass for chrome over content. Keep the blur, opacity, and edge treatment consistent across themes, and use the active palette for the tint and edge color. Sample in screen coordinates so glass aligns in the main window, menus and sheets. Use the shared surface fill when no backdrop is available.

## Shapes

Use the shared cover, tile and panel shapes for their respective surfaces. Round the top corners of sheets and use circular outlines for icon controls and pill actions.

## Components

- Use a single glass surface for tabs. Keep the capsule shape and filled selected segment in both themes, using each theme's surface colors and readable label contrast.
- Use the shared press treatment for controls and the shared effects spring for selection changes.
- In the Viewer, a tap on the media toggles the chrome. Use the dedicated playback button to start or pause video.
