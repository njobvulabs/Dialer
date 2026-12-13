# UI Design Specifications

## General guidelines
- **Immersive full‑screen mode**: controlled by `shouldBeImmersive` in `MainActivity`. A screen inside `MainActivity`'s immersive‑branch `Scaffold` is inset by `innerPadding` (`Box.padding(innerPadding)`); screens outside must self‑inset.
- **Edge‑to‑edge**: `enableEdgeToEdge` on `MainActivity`; status/navigation bars can be hidden via `WindowInsetsController` with `BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE`.
- **Glassmorphism**: use `FloatingTopBar(useGlass = viewModel.useGlassmorphism.value)`. The `useGlassmorphism` flag lives in `MainViewModel`; when true the bar gets a translucent glass tint.
- **No on‑screen back buttons** for immersive tools – rely on system back gesture/`MainActivity` handler. If a back button is present, it must call `closeImmersive()`.

## Layout & sizing
- **Screen widths**: wide/landscape content constrained to `AppContentMaxWidth = 840.dp` via `Modifier.landscapeContentWidth(...)`.
- **Grid columns**: launcher uses `viewModel.launcherColumns` (`-1` → `GridCells.Adaptive(72.dp)`, else `Fixed(4|5)`). List mode forces `GridCells.Fixed(1)`.
- **Tile size**: `viewModel.launcherTileSize` (0 Compact / 1 Default / 2 Large) scales swatch 48/56/64.dp and icon to half.
- **Icon shape**: `viewModel.launcherIconShape` (`0` Rounded / 1 Circle / 2 Square / 3 Squircle, default `0`), applied via `appIconShape()`.
- **Clock/header**: `ClockHeader` refreshes every second only while started (`repeatOnLifecycle(STARTED)`); shared by Home and Tools & Dashboard page.
- **FloatingTopBar signature**: `fun FloatingTopBar(modifier, contentPadding, shape, useGlass, glassTint, content: @Composable RowScope.() -> Unit)`. Usage: `FloatingTopBar(useGlass = ...) { Text("Title", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f)) }`.

## Typography & colors
- **Material 3 1.4 tokens**: `ColorScheme` has 48 roles (`surfaceDim`, `surfaceBright`, `inversePrimary`, `surfaceTint`, `scrim`, `outlineVariant`, 8 `*Fixed` roles, etc.). `Shape` has `largeIncreased`, `extraLargeIncreased`, `extraExtraLarge` plus `medium`, `small`, `extraSmall`.
- **App‑defined tokens** live in:
  - `Color.kt` – ~44 extra roles (e.g., `onSurface`, `primaryContainer`, `error`, etc.).
  - `Shape.kt` – `AppShapes` + `AppCornerRadius` (`xs` 3 dp, `sm` 10 dp, `md` 14 dp, `pill` 21 dp, `xl` 24 dp).
  - `Type.kt` – 15 roles (`titleLarge`, `titleMedium`, `bodyLarge`, …) normalized to M3 defaults.
- **Never hard‑code `Color(0xFF…)`** for themed areas – use `MaterialTheme.colorScheme.*` or the app token equivalents.
- **Search field**: 40 dp tall, `AppCornerRadius.pill`, `bodyMedium` 14 sp, 18 dp icons, `surfaceContainerHigh` fill, `outlineVariant` border turning `primary` on focus. Clear target 48 dp.
- **Section chips / filter chips**: use `surfaceContainer` + 0 elevation to match existing row look; do not elevate.

## Component usage
- **FloatingTopBar**: always import from `com.example.ui.components.FloatingTopBar` (not Material3). Content is a `Row`; title text uses `Modifier.weight(1f)`. The bar may include trailing actions (e.g., search icon, gear) placed after the title with `Spacer(Modifier.width(...))`.
- **SearchIconButton**: `(isActive: Boolean, onClick: () -> Unit, contentDescription: String = "Search")`. Use `isActive = searchVisible || query.isNotEmpty()` for tint.
- **SearchToggleField**: composed of `SearchIconButton` + `AppSearchField`; the caller places the icon in its own header row; the field appears below when `visible` is true.
- **AppListRow**: has no `onLongClick` – selection mode and delete use `Modifier.combinedClickable` + checked overlay.
- **PillTabRow**: supports `labelOnlyWhenSelected`, `badges: Map<String, Int>`, `iconFor: (String) -> ImageVector?`. `labelOnlyWhenSelected` is ignored when `iconFor` is null.
- **StatusChip / ChipTone**: use `surfaceContainer` + 0 elevation; tone (`error`, `success`, `warning`) sets text color via `MaterialTheme.colorScheme.*`.

## Accessibility
- All interactive elements must have a non‑null `contentDescription` (TalkBack).
- Icons that convey meaning must have content descriptions; decorative icons may use `null` if context already provides the label.
- Colour contrast follows Material 3 roles; do not rely on hard‑coded foreground/background pairs.

## Recent changes (as of 2026‑12‑13)
- Back buttons removed from Video Downloader and OCR top bars; UI now relies on system back gesture.
- Settings search moved to a top‑bar icon that toggles the search field (`SearchIconButton` + `remember { mutableStateOf(false) }`).
- All hard‑coded `Color(0xFF…)` in ContactsScreen/CallHistoryScreen replaced with `MaterialTheme.colorScheme.primary/secondary/tertiary/error`.
- Search‑clear target corrected to 48 dp in `DesignSystem.kt`.
- Glassmorphism wired to `FloatingTopBar` on Video Downloader, OCR, and other immersive screens.