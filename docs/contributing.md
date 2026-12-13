# Contributing

## Getting started
1. **Fork the repo** and clone your fork.
2. Create a new branch off `main` (e.g., `feat/xxx`, `fix/xxx`).
3. Make your changes following the project conventions.
4. Run the offline build & tests to confirm no new lint errors:
   ```bash
   gradle :app:assembleDebug --offline
   gradle :app:lintDebug --offline --no-configuration-cache
   ```
5. Commit with a clear, concise message (see format below).

## Commit message format
```
<type>(<scope>): <subject>

<optional body>

<optional footer>
```
- **type**: `feat`, `fix`, `docs`, `style`, `refactor`, `test`, `chore`.
- **scope**: area of the codebase (e.g., `ui`, `sandbox`, `settings`).
- **subject**: short (<72 chars) description, imperative mood, no period.
- **body**: optional, longer explanation.
- **footer**: optional, e.g., `Closes #123`.

Example:
```
feat(settings): move search bar to top‑bar icon

- Add SearchIconButton in FloatingTopBar
- Toggle state with remember { mutableStateOf(false) }
- Show AppSearchField conditionally below the top bar
```

## Code conventions (quick reference)
- **Namespace**: all source under `com.example`.
- **Imports**: use `com.example.ui.*` for UI components; never `androidx.compose.material.icons.*` directly – go through `AppIcons` wrapper.
- **Shape tokens**: defined in `AppShapes` / `AppCornerRadius`; do not hard‑code `RoundedCornerShape(n.dp)` values that match a token – the sweep script will replace them.
- **Icon naming**: all icons must be referenced via `AppIcons.X`; add new icons to the `object AppIcons` wrapper first.
- **Theming**: use `MaterialTheme.colorScheme`, `shapes = AppShapes`, `typography = AppTypography`; never hard‑code colors like `Color(0xFF…)`.
- **Glassmorphism**: pass `useGlass = viewModel.useGlassmorphism.value` to `FloatingTopBar`; the boolean lives in `MainViewModel`.
- **Search fields**: clear target 48 dp; use `AppSearchField` with `onClose`; toggle visibility with `SearchIconButton` + `remember { mutableStateOf(false) }`.
- **Back handling**: immersive tools rely on system back gesture; remove on‑screen `IconButton` back unless explicitly needed.
- **Lint**: the project has ~151 pre‑existing errors; ensure your changes do not add new ones.

## Pull request process
1. Push your branch.
2. Open a PR against `main` in the origin repo (`https://github.com/njobvulabs/Dialer.git`).
3. The PR must pass the offline lint check with **no new errors**.
4. At least one maintainer must approve.
5. After merge, the branch can be deleted.

## Branch rules
- Work on `main` only via feature branches; never commit directly to `main`.
- Prefix branch names with the type: `feat/`, `fix/`, `doc/`, `refactor/`, `test/`.
- Keep commits atomic and focused on a single concern.

## Quick sanity check before PR
- `gradle :app:compileDebugKotlin --offline --no-daemon -q` compiles without errors.
- `gradle :app:assembleDebug --offline` produces a debug APK.
- `git diff --check` shows no whitespace issues.