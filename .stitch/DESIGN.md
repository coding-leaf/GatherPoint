---
name: GatherPoint Warm Hearth
colors:
  background: '#f6f4ef'
  on-background: '#1c1917'
  surface: '#f6f4ef'
  surface-dim: '#eae6de'
  surface-bright: '#ffffff'
  surface-container-lowest: '#ffffff'
  surface-container-low: '#f6f4ef'
  surface-container: '#efece6'
  surface-container-high: '#e4dfd5'
  surface-container-highest: '#d6cfc4'
  surface-variant: '#efece6'
  on-surface: '#1c1917'
  on-surface-variant: '#57534e'
  inverse-surface: '#111111'
  inverse-on-surface: '#ffffff'
  outline: '#6b6560'
  outline-variant: '#cfc8bc'
  surface-tint: '#c2410c'
  primary: '#c2410c'
  on-primary: '#ffffff'
  primary-container: '#fff1e8'
  on-primary-container: '#9a3412'
  inverse-primary: '#fed7aa'
  secondary: '#146c4b'
  on-secondary: '#ffffff'
  secondary-container: '#e8f5ee'
  on-secondary-container: '#146c4b'
  tertiary: '#92400e'
  on-tertiary: '#ffffff'
  tertiary-container: '#fef3c7'
  on-tertiary-container: '#92400e'
  error: '#b91c1c'
  on-error: '#ffffff'
  error-container: '#fee2e2'
  on-error-container: '#b91c1c'
  waiter-alert: '#ef4444'
  waiter-alert-container: '#2a1215'
typography:
  display-lg:
    fontFamily: PingFang SC, Noto Sans SC, Roboto, system-ui, sans-serif
    fontSize: 32px
    fontWeight: '800'
    lineHeight: 36px
    letterSpacing: -0.03em
  headline-md:
    fontFamily: PingFang SC, Noto Sans SC, Roboto, system-ui, sans-serif
    fontSize: 20px
    fontWeight: '700'
    lineHeight: 26px
    letterSpacing: -0.02em
  title-card:
    fontFamily: PingFang SC, Noto Sans SC, Roboto, system-ui, sans-serif
    fontSize: 16px
    fontWeight: '700'
    lineHeight: 22px
    letterSpacing: -0.01em
  body-base:
    fontFamily: PingFang SC, Noto Sans SC, Roboto, system-ui, sans-serif
    fontSize: 14px
    fontWeight: '500'
    lineHeight: 20px
    letterSpacing: '0'
  label-caption:
    fontFamily: PingFang SC, Noto Sans SC, Roboto, system-ui, sans-serif
    fontSize: 12px
    fontWeight: '600'
    lineHeight: 16px
    letterSpacing: '0'
rounded:
  sm: 10px
  DEFAULT: 12px
  md: 14px
  lg: 16px
  xl: 22px
  full: 999px
spacing:
  unit: 4px
  xs: 4px
  sm: 8px
  md: 12px
  lg: 16px
  xl: 24px
  gutter: 12px
  margin-mobile: 16px
  touch-min: 48px
---

# Design System: 聚点 GatherPoint (Warm Hearth)

> **Extraction Source**: [gatherpoint-v2-prototype.html](file:///d:/code/Workspace/AndroidProjectEND/workspace/docs/gatherpoint-v2-prototype.html) & [ui-spec.md](file:///d:/code/Workspace/AndroidProjectEND/workspace/docs/ui-spec.md)  
> **Usage Role**: Single visual source of truth for Android Jetpack Compose Material 3 (`com.gatherpoint.mvp`), zero-build Companion H5 (`web/`), and Stitch screen exploration. Prototype layouts are reference blueprints; this `DESIGN.md` governs visual consistency during Vibe Coding.

---

## 1. Visual Theme & Atmosphere

GatherPoint evokes the warmth of an evening dinner table shared among close friends rather than the sterile glare of a generic map utility or corporate SaaS dashboard. The interface sits on a tactile, sunlit warm limestone canvas (`#F6F4EF`) paired with borderless pure porcelain cards (`#FFFFFF`) lifted by whisper-soft warm shadows. Rather than boxing content behind harsh gray borders, hierarchy breathes through generous 12–16px surface separation, crisp typographic weight contrast, and restrained bursts of burnt cinnabar orange (`#C2410C`).

The atmosphere balances **approachable local hospitality** with **3-second decision clarity**. Information density is tightly disciplined for compact `360×800dp` Android handsets and mobile browsers: every screen prioritizes one unmistakable conclusion (rain countdown, fairness match score, or arrival status) and defers secondary detail into expandable disclosures or modal bottom sheets. When live third-party data is incomplete (missing venue photos or missing average spend), the UI remains honest and composed—falling back to warm tinted category iconography and neutral muted badges rather than broken frames or invented estimates.

---

## 2. Color Palette & Roles

### Primary Foundation
- **Warm Limestone Canvas (`#F6F4EF`)** — Global application background across Android Compose and Companion H5; softens glare while keeping white cards distinct without borders.
- **Pure Porcelain Surface (`#FFFFFF`)** — Elevated content cards, bottom navigation bar, and modal headers, separated from canvas by soft warm ambient elevation (`0 2px 10px rgba(28,25,23,0.06)`).
- **Soft Oat Container (`#EFECE6`)** — Recessed surfaces including segmented control tracks, text inputs, secondary button fills, and honest missing-data pills (`人均待定`).
- **Warm Sand Stage (`#EAE6DE`)** — Outer presentation backdrop and map terrain tint.
- **Pressed Oat (`#E4DFD5`) & Warm Stone (`#D6CFC4`)** — Secondary button hover/active feedback, inactive precipitation bars, and subtle map marker outlines.

### Accent & Interactive
- **Hearth Cinnabar Orange (`#C2410C`)** — Primary call-to-action buttons (`开始算公平方案`, `定案发海报`, `一键高德导航`), active navigation indicators, active segment labels, and selected card borders (`1.5px` stroke). Verified **5.17:1** WCAG AA contrast with pure white text.
- **Deep Burnt Rust (`#9A3412`)** — Pressed primary button state and high-emphasis warm gradient anchor.
- **Warm Apricot Tint (`#FFF1E8`)** — Active bottom-nav indicator pill, selected chip fill, highlighted recommended route card fill, and missing-photo category vector tile background.

### Typography & Text Hierarchy
- **Charcoal Espresso (`#1C1917`)** — Primary titles, venue names, core numbers, and high-emphasis body copy (**16.8:1** on white).
- **Warm Slate (`#57534E`)** — Secondary descriptions, venue sub-routes, match rationales, and inactive segmented labels (**7.4:1** on white).
- **Muted Umber (`#6B6560`)** — Captions, metadata timestamps, and helper copy; calibrated specifically to clear WCAG AA across all three light surfaces (`5.74:1` on `#FFFFFF`, `5.23:1` on `#F6F4EF`, `4.87:1` on `#EFECE6`).

### Functional States
- **Jade Safe (`#146C4B` text on `#E8F5EE` soft mint wash)** — Positive confirmation states: same-mall indoor rain protection (`同楼零淋雨`), submitted form checkmarks, safe-to-order menu items, arrived check-ins, and carpool matches.
- **Amber Ochre (`#92400E` text on `#FEF3C7` soft honey wash)** — Gentle attention banners: WeChat in-app browser redirect guidance, countdown reminders, pending member count, and dishes requiring modification (`需嘱微调`).
- **Crimson Alert (`#B91C1C` text on `#FEE2E2` soft blush wash)** — Hard blockers and safety stops: dietary allergens (`忌口避雷`), hard-constraint conflicts, venue blacklisting, and official weather warnings.
- **Obsidian Waiter Mode (`#111111` canvas, `#FFFFFF` display text, `#EF4444` alert borders on `#2A1215` cards)** — Dedicated full-screen high-contrast theme used solely for showing dietary allergies to restaurant staff in dim or noisy rooms (triggers automatic screen brightness boost).

---

## 3. Typography Rules

### Hierarchy & Weights
The system relies on native platform sans-serif stacks (**PingFang SC / Noto Sans SC / Roboto**) for zero webfont download latency, fast CJK rendering, and native Android familiarity. All numeric values—temperatures, prices (`¥78/人`), commute durations (`28分`), scores (`93分`), and subway last-train times (`22:45`)—must enable **`tabular-nums`** (`fontFeatureSettings = "tnum"` in Compose).

- **Display (`32px / 800 ExtraBold`, line-height `36px`, tracking `-0.03em`)** — Hero current temperature on the Travel card and primary headline on the full-screen Waiter Dietary Card.
- **Page Title (`20px / 700 Bold`, line-height `26px`, tracking `-0.02em`)** — Top bar screen titles and city switcher.
- **Card Title (`16px / 700 Bold`, line-height `22px`, tracking `-0.01em`)** — Restaurant names (full-width Row 1 so 15 Chinese characters stay untruncated) and primary section headers.
- **Body (`14px / 500–600 Medium`, line-height `20px`, tracking `0`)** — Button labels, core metrics, chat bubbles, and member names.
- **Caption (`12px / 600 SemiBold` or `400 Regular`, line-height `16px`, tracking `0`)** — Hard minimum font size across the entire app (no `<12px` text anywhere). Used for status pills, navigation labels, subtitles, and metadata.

### Spacing Principles
- Tight negative tracking (`-0.02em` to `-0.03em`) anchors bold display numbers and CJK titles cleanly, while body and captions remain neutral (`0`) for effortless scanning.
- Strict 1–2 line clamping on recommendation reasons prevents cards from stretching beyond `230px` height inside the map bottom sheet.
- Human-first copy rule: zero technical or engineering jargon may appear in user-facing labels.

---

## 4. Component Stylings

### Buttons
- **Shape & Target**: `12px` rounded rectangle (`16px` horizontal padding), strict **`48px` minimum height** for primary and secondary action buttons; compact inline header pills use `999px` full pill radius (`36–40px` visual height with `48px` touch slop).
- **Primary**: Solid `#C2410C` fill with `#FFFFFF` bold text, darkening to `#9A3412` on press with subtle `scale(0.98)` tactile feedback (`120–160ms cubic-bezier(0.22, 1, 0.36, 1)`).
- **Secondary**: Solid `#EFECE6` fill with `#1C1917` text (`#E4DFD5` pressed), zero border.
- **Tint / Danger**: `#FFF1E8` + `#C2410C` for gentle bridge actions (`约人去这 →`, quick chat import); `#FEE2E2` + `#B91C1C` for destructive or blacklist actions.
- **Sticky Footer Bar**: Anchored bottom CTA containers use a smooth vertical gradient fade into solid `#F6F4EF` (`rgba(246,244,239,0.15) → #F6F4EF 28%`) so scrolled cards never bleed visually beneath the button.

### Cards & Plan Containers
- **Borderless Surface Rule**: Standard cards use `#FFFFFF` fill, `16px` corner radius, `14px` padding, `12px` bottom margin, and `0 2px 10px rgba(28,25,23,0.06)` warm shadow—**never a gray `1px` border**.
- **Selected State**: Adds a `1.5px solid #C2410C` outline (and optional `#FFF1E8` fill on recommended transit options).
- **Compact Gathering Plan Card (`≤230px` height)**:
  - Row 1: Full-width venue title + right-aligned `#FFF1E8` / `#C2410C` score pill (`93分`).
  - Row 2: `56×56px` rounded (`12px`) venue thumbnail (falling back cleanly to `#FFF1E8` tile + `#C2410C` food vector glyph when photos are absent) alongside rating, honest cost (`¥54/人` or muted `人均待定`), semantic pill (`同楼零淋雨`), second-stop link, and single-line `tabular-nums` summary.
  - Row 3: Concise 1–2 line rationale.
  - Row 4: Two-button action bar (`1fr` secondary `换一家` + `1.45fr` primary `定案发海报`); no horizontal swipe-to-dismiss inside bottom sheets to avoid Android edge-back gesture conflict.

### Navigation & Segmented Controls
- **Bottom Navigation (Android M3)**: `70px` pure white bar with soft upward shadow (`0 -2px 12px rgba(28,25,23,0.06)`), 4 equal columns (`出行`, `聚点`, `AI 助手`, `足迹`), `52×28px` `#FFF1E8` active icon pill, `20px` outlined stroke icons (`stroke-width: 2`).
- **Segmented Controls**: Full-pill `#EFECE6` recessed track (`3px` inner padding) holding an elevated `#FFFFFF` active thumb with `#C2410C` bold text and subtle shadow. Used for 2-way (`只吃正餐 | 正餐 + 室内续摊`, `目的地周边 | 我当前附近`, `生活对话 | 拍菜单`) and 3-way (`最公平 | 最省钱 | 高口碑`) switches.

### Inputs & Forms
- Borderless `#EFECE6` rounded (`10–12px`) filled fields (`≥42px` height) without heavy outline clutter; combined Origin → Destination bars stack two rows separated by a hairline `rgba(28,25,23,0.07)` divider with semantic green/orange anchor dots.
- Selection chips (`36px+` pill height) toggle from `#EFECE6` neutral fill to `#FFF1E8` fill + `1.5px #C2410C` stroke when active.

### Domain-Specific Components
- **3-Stop Map Bottom Sheet**: `22px` top corner radius, `#F6F4EF` sheet body, `#CFC8BC` centered grabber pill, snapping cleanly across `28%` (map focus), `58%` (split compare), and `88%` (deep browse). Map overlay renders only the active plan's dashed member polylines and compact circular initial pins with dark `#1C1917` minute pills (`28分`).
- **Two-State Companion H5 Confirmation Card**: Submitting preferences immediately replaces the form with a reassuring green-check confirmation card summarizing submitted choices and explicitly advising the user they can close the browser and wait for the poster in WeChat.
- **3-Bucket Menu Advisor & Full-Screen Waiter Card**: Color-coded 3-column filter tabs (`忌口避雷` / `需嘱微调` / `放心推荐`) paired with an anchored primary CTA launching the `#111111` pure-black full-screen allergy warning card.

---

## 5. Layout Principles

### Grid & Structure
- **Mobile-First Compact Baseline**: Designed around **`360×760–800dp`** single-column vertical flow (`16px` left/right screen margin, yielding `328dp` inner content width).
- **Strict Column Cap**: Never exceed 2 side-by-side info cards (3-column grids are permitted only for compact equal-width controls like 3-way segmented tabs, 3-bucket counters, or minimal 3-stat strips; 4-column grids only for short 3-character check-in buttons).
- **Dual-Device Desktop Showcase**: Side-by-side centered stage (`max-width: 1120px`, `36px` gap) displaying live-synced Android and Companion H5 frames; collapses cleanly to single-column stacked frames below `820px`.

### Whitespace Strategy
- Built on a `4px` base unit (`8px` intra-element gap, `12px` card-to-card vertical rhythm, `14–16px` card padding, `16px` viewport edges).
- Progressive disclosure keeps primary screens calm: weather indices fold behind a single summary row; LangGraph multi-step tool checks collapse into one `已完成 4 项实时核查 ▾` capsule once finished; full 5-dimension score breakdowns open in a modal bottom sheet.

### Alignment & Visual Balance
- Left-aligned editorial scanning throughout cards and forms; centered alignment reserved strictly for empty states, QR invite cards, and post-submission confirmation cards.
- Numeric comparison values (prices, totals, times) align flush-right with `tabular-nums` for vertical eye scanning.

### Responsive Behavior & Touch
- Every interactive control satisfies `≥48×48dp` effective touch target (or `≥40px` visual control padded to `48dp` hit area).
- All animations honor `@media (prefers-reduced-motion: reduce)` by dropping transitions to instant state changes.

---

## 6. Design System Notes for Stitch & Vibe Coding

### Language to Use
Describe screens as **warm, tactile, sunlit mobile utility design**: "warm limestone canvas (`#F6F4EF`), borderless pure white rounded cards (`16px`) with whisper-soft warm shadows, burnt cinnabar orange (`#C2410C`) primary buttons and accents, generous 12–16px spacing, tabular numbers for prices and commute times, Material 3 mobile proportions (`360×800dp`), honest muted badges when data is unavailable, zero harsh gray borders."

### Color References
- Background canvas: **Warm Limestone** (`#F6F4EF`)
- Card surface: **Pure Porcelain** (`#FFFFFF`)
- Recessed subtle fill: **Soft Oat** (`#EFECE6`)
- Brand primary CTA: **Hearth Cinnabar Orange** (`#C2410C`), tint **Warm Apricot** (`#FFF1E8`)
- Primary ink: **Charcoal Espresso** (`#1C1917`), secondary **Warm Slate** (`#57534E`), muted **Muted Umber** (`#6B6560`)
- Semantics: **Jade Safe** (`#146C4B` on `#E8F5EE`), **Amber Ochre** (`#92400E` on `#FEF3C7`), **Crimson Alert** (`#B91C1C` on `#FEE2E2`)
- Special high-contrast mode: **Obsidian Waiter Card** (`#111111` bg, `#FFFFFF` text, `#EF4444` alert boxes)

### Component Prompts
1. **Map + Plan Bottom Sheet (Android)**: "Mobile Android screen (`360×800dp`) using the GatherPoint Warm Hearth design system: top 42% shows a clean sunlit urban map with dashed commute lines from 5 circular initial avatar pins (`28分`, `19分`) converging on a burnt cinnabar orange (`#C2410C`) commercial hub pin; bottom 58% is a rounded (`22px`) warm limestone (`#F6F4EF`) bottom sheet with a 3-way pill segmented control (`最公平 / 最省钱 / 高口碑`) and borderless white (`#FFFFFF`, `16px` radius) restaurant combo cards featuring a `56×56px` rounded thumbnail, `93分` warm apricot badge, soft mint `同楼零淋雨` pill, and two `48px` bottom buttons (`换一家` soft oat secondary, `定案发海报` cinnabar orange primary)."
2. **Travel Briefing & Commute Compare (Android)**: "Mobile Android screen on `#F6F4EF` warm limestone canvas with borderless `#FFFFFF` `16px`-radius cards: top card displays bold `32px` tabular temperature (`14°`), burnt orange rain alert line, and a compact 2-hour bar chart with a single-line expandable footer; middle card shows a recessed `#EFECE6` origin-to-destination input block with green/orange dots, one highlighted `#FFF1E8` bordered recommended transit card (`¥4`), and two compact alternative rows; bottom card shows a 2-way anchor toggle (`目的地周边 | 我当前附近`) with horizontal pill filters and a single nearest-facility navigation bar."
3. **Zero-Install Companion H5 Confirmation**: "Clean mobile web page on `#F6F4EF` canvas with a soft honey (`#FEF3C7`/`#92400E`) top browser guidance strip and a single centered white (`#FFFFFF`, `16px` radius) confirmation card featuring a soft mint (`#E8F5EE`/`#146C4B`) circular checkmark, bold `已提交给团长` heading, recessed `#F6F4EF` summary box of the user's station/budget/dietary restrictions, calm helper text advising they can close the tab, and a full-width `#EFECE6` secondary edit button."

### Incremental Iteration
- **Compose Translation Rule**: Map the YAML `colors` block directly into `GatherPointColorScheme` (`MaterialTheme.colorScheme`) plus a small `GatherPointExtendedColors` composition local (`safeBg/safeFg`, `warnBg/warnFg`, `waiterBg/waiterAlert`) so Android and `web/` CSS custom properties never drift.
- **Anti-Drift Rule during Vibe Coding**: Always attach `.stitch/DESIGN.md` as visual context when generating new Compose screens or H5 views; treat the HTML prototype as a flexible functional reference, while strictly enforcing the colors, `≥12sp` type floor, `≥48dp` touch targets, borderless cards, and honest missing-data fallbacks defined here.
